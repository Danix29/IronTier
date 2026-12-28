// The public folder of the backend with its headers, as Cloudflare serves it.
import { readFile } from "node:fs/promises";
import { createServer } from "node:http";
import { extname } from "node:path";

const root = new URL("../../backend/public", import.meta.url);
const types = { ".html": "text/html", ".js": "text/javascript", ".css": "text/css", ".webmanifest": "application/manifest+json", ".png": "image/png", ".woff2": "font/woff2" };
const policy = /Content-Security-Policy: (.+)/.exec(await readFile(new URL(`${root}/_headers`), "utf8"))[1];

export async function serve() {
  const server = createServer(async (request, response) => {
    const { pathname } = new URL(request.url, "http://localhost");
    const path = pathname.endsWith("/") ? `${pathname}index.html` : pathname;
    try {
      const content = await readFile(new URL(root + path));
      response.writeHead(200, { "Content-Type": types[extname(path)], "Content-Security-Policy": policy }).end(content);
    } catch {
      response.writeHead(404).end();
    }
  });
  await new Promise((resolve) => server.listen(0, "127.0.0.1", resolve));
  return { url: `http://localhost:${server.address().port}/app/`, close: () => new Promise((resolve) => server.close(resolve).closeAllConnections()) };
}
