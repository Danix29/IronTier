import type { ContentfulStatusCode } from "hono/utils/http-status";

/** An expected failure. `code` is part of the API: the app translates it for the user. */
export class ApiError extends Error {
  constructor(
    readonly status: ContentfulStatusCode,
    readonly code: string,
    readonly details: Record<string, unknown> = {},
  ) {
    super(code);
  }
}

export const notFound = (): ApiError => new ApiError(404, "not_found");
export const invalid = (): ApiError => new ApiError(400, "invalid_request");
