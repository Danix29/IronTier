import { ml_dsa44 } from "@noble/post-quantum/ml-dsa.js";
import { fromBase64url } from "./codes";

type Bytes = Uint8Array<ArrayBuffer>;

/** How a request may be signed. A new one is another entry in SCHEMES and another value of the X-Auth-Alg header. */
export interface Scheme {
  /** Starts every signed message, so a signature of one scheme never means anything in another. */
  label: string;
  /** Characters of a signature in base64url. */
  signatureLength: number;
  verify(publicKey: Bytes, signature: Bytes, message: Bytes): Promise<boolean>;
}

const encoder = new TextEncoder();
const ED25519_KEY_BYTES = 32;
const ED25519_SIGNATURE_BYTES = 64;
const HYBRID_CONTEXT = encoder.encode("irontier-v2");

async function verifyEd25519(publicKey: Bytes, signature: Bytes, message: Bytes): Promise<boolean> {
  try {
    const key = await crypto.subtle.importKey("raw", publicKey, "Ed25519", false, ["verify"]);
    return await crypto.subtle.verify("Ed25519", key, signature, message);
  } catch {
    return false; // Not a valid point of the curve.
  }
}

/**
 * With the ML-DSA of the runtime: the one in JavaScript took up to 20 ms of CPU on Cloudflare, and the free plan gives 10.
 * That API may still change, so the one in JavaScript steps in when the runtime cannot do it. Both accept the same.
 */
async function verifyMlDsa(publicKey: Bytes, signature: Bytes, message: Bytes): Promise<boolean> {
  const algorithm = { name: "ML-DSA-44", context: HYBRID_CONTEXT };
  try {
    const key = await crypto.subtle.importKey("raw-public", publicKey, algorithm, false, ["verify"]);
    return await crypto.subtle.verify(algorithm, key, signature, message);
  } catch {
    try {
      return ml_dsa44.verify(signature, message, publicKey, { context: HYBRID_CONTEXT });
    } catch {
      return false; // Malformed.
    }
  }
}

/** The only one of the apps before 0.4.0, which send no header. */
export const CLASSIC: Scheme = { label: "irontier-v1", signatureLength: 86, verify: verifyEd25519 };

/** Both signatures must be valid, so breaking one of the algorithms is not enough. The cheap one goes first. */
export const HYBRID: Scheme = {
  label: "irontier-v2\ned25519+mldsa44",
  signatureLength: 3_312,
  verify: async (publicKey, signature, message) =>
    (await verifyEd25519(publicKey.slice(0, ED25519_KEY_BYTES), signature.slice(0, ED25519_SIGNATURE_BYTES), message)) &&
    verifyMlDsa(publicKey.slice(ED25519_KEY_BYTES), signature.slice(ED25519_SIGNATURE_BYTES), message),
};

const SCHEMES = new Map([["ed25519+mldsa44", HYBRID]]);

/** Undefined when the server does not know the algorithm. */
export const schemeOf = (algorithm: string | null): Scheme | undefined => (algorithm === null ? CLASSIC : SCHEMES.get(algorithm));

/** What the key of the first version signs to hand its account over to a hybrid one, and to no other. */
export async function isHandOver(previous: { publicKey: string; signature: string }, publicKey: string): Promise<boolean> {
  const [key, signature] = [fromBase64url(previous.publicKey), fromBase64url(previous.signature)];
  return !!key && !!signature && verifyEd25519(key, signature, encoder.encode(`irontier-upgrade\n${publicKey}`));
}
