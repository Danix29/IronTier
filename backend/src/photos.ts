/** KV deletes each photo by itself after this time. */
export const PHOTO_TTL_SECONDS = 172_800;
export const MAX_PHOTO_BYTES = 80 * 1024;

export const photoKey = (userId: string, sessionId: number): string => `${userId}:${sessionId}`;

/** From here on nobody can reach them, whatever happens to the files. Answers which ones there were. */
export const hidePhotos = (db: D1Database, userId: string): D1PreparedStatement =>
  db.prepare("UPDATE sessions SET photo_expires_at = 0 WHERE user_id = ? AND photo_expires_at > 0 RETURNING id").bind(userId);

/** Erases the files of the photos that [hidePhotos] answered. One that resists expires by itself. */
export async function deletePhotos(env: Env, userId: string, hidden: D1Result): Promise<void> {
  const ids = (hidden.results as { id: number }[]).map(({ id }) => id);
  await Promise.all(ids.map((id) => env.EPHEMERAL_PHOTOS.delete(photoKey(userId, id))));
}

const HAS_ALPHA = 0x10;
/** Color profile, EXIF, XMP and animation. */
const FORBIDDEN_FLAGS = 0x20 | 0x08 | 0x04 | 0x02;

/**
 * A complete WebP with one still image and nothing else: metadata could hold the place where it was taken, and
 * without looking at the image this would store any file.
 */
export function isCleanWebp(bytes: Uint8Array<ArrayBuffer>): boolean {
  const text = (offset: number) => String.fromCharCode(...bytes.subarray(offset, offset + 4));
  const view = new DataView(bytes.buffer, bytes.byteOffset, bytes.byteLength);
  if (bytes.length < 20 || text(0) !== "RIFF" || text(8) !== "WEBP" || view.getUint32(4, true) !== bytes.length - 8) return false;

  const names: string[] = [];
  let flags = 0;
  let offset = 12;
  while (offset + 8 <= bytes.length) {
    const name = text(offset);
    const size = view.getUint32(offset + 4, true);
    const content = bytes.subarray(offset + 8, offset + 8 + size);
    if (content.length !== size || !startsAsItShould(name, content)) return false;
    if (name === "VP8X") flags = content[0]!;
    names.push(name);
    offset += 8 + size + (size % 2);
  }
  if (offset !== bytes.length || flags & FORBIDDEN_FLAGS) return false;
  // The only orders with a single image. Transparency goes apart only in the lossy format, and has to be announced.
  const order = names.map((name) => name.trim()).join(" ");
  return ["VP8", "VP8L", "VP8X VP8", "VP8X VP8L"].includes(order) || (order === "VP8X ALPH VP8" && (flags & HAS_ALPHA) !== 0);
}

function startsAsItShould(name: string, content: Uint8Array): boolean {
  switch (name) {
    case "VP8X":
      return content.length === 10;
    case "ALPH":
      return content.length > 1;
    case "VP8L":
      return content.length >= 5 && content[0] === 0x2f;
    // A key frame and its start code.
    case "VP8 ":
      return content.length >= 10 && (content[0]! & 1) === 0 && content[3] === 0x9d && content[4] === 0x01 && content[5] === 0x2a;
    default:
      return false;
  }
}
