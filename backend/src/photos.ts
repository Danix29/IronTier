/** KV deletes each photo by itself after this time. */
export const PHOTO_TTL_SECONDS = 172_800;
export const MAX_PHOTO_BYTES = 80 * 1024;

export const photoKey = (userId: string, sessionId: number): string => `${userId}:${sessionId}`;

/** Erases the photos that have not expired yet. */
export async function deletePhotos(env: Env, userId: string): Promise<void> {
  const { results } = await env.DB.prepare("SELECT id FROM sessions WHERE user_id = ? AND photo_expires_at > ?")
    .bind(userId, Date.now())
    .all<{ id: number }>();
  await Promise.all(results.map(({ id }) => env.EPHEMERAL_PHOTOS.delete(photoKey(userId, id))));
  await env.DB.prepare("UPDATE sessions SET photo_expires_at = 0 WHERE user_id = ? AND photo_expires_at > 0").bind(userId).run();
}

/** A complete WebP with an image and without metadata, which could hold the place where it was taken. */
export function isCleanWebp(bytes: Uint8Array<ArrayBuffer>): boolean {
  const text = (offset: number) => String.fromCharCode(...bytes.subarray(offset, offset + 4));
  const view = new DataView(bytes.buffer, bytes.byteOffset, bytes.byteLength);
  if (bytes.length < 20 || text(0) !== "RIFF" || text(8) !== "WEBP" || view.getUint32(4, true) !== bytes.length - 8) return false;

  let hasImage = false;
  let offset = 12;
  while (offset + 8 <= bytes.length) {
    const chunk = text(offset);
    // An allow list: anything else is metadata or something unknown.
    if (!["VP8 ", "VP8L", "VP8X", "ALPH"].includes(chunk)) return false;
    hasImage ||= chunk === "VP8 " || chunk === "VP8L";
    const size = view.getUint32(offset + 4, true);
    offset += 8 + size + (size % 2);
  }
  return hasImage && offset === bytes.length;
}
