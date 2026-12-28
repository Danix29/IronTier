import { DurableObject } from "cloudflare:workers";
import { liveMessage } from "./schemas";

const MAX_PEOPLE = 8;
const MAX_MESSAGE_CHARS = 512;
const LIFETIME_MS = 6 * 3_600_000;
/** Time to come back after losing the connection before an empty room is erased. */
const EMPTY_GRACE_MS = 10 * 60_000;
const WINDOW_MS = 60_000;
const MAX_MESSAGES_PER_WINDOW = 30;

export const CLOSE_REPLACED = 4000;
const CLOSE_EXPIRED = 4001;
const CLOSE_POLICY = 1008;
const CLOSE_BROKEN = 1011;

/** Lives in the socket itself, so it survives hibernation without writing to storage. */
interface Attachment {
  id: string;
  name: string;
  windowStart: number;
  messages: number;
  /** The others already know that this connection is over. */
  isGone?: boolean;
}

/**
 * One live training room. It sleeps between messages (WebSocket Hibernation), so an open but quiet room costs
 * nothing, and it keeps no history: only when it expires.
 */
export class LiveRoom extends DurableObject<Env> {
  constructor(ctx: DurableObjectState, env: Env) {
    super(ctx, env);
    ctx.setWebSocketAutoResponse(new WebSocketRequestResponsePair("ping", "pong"));
  }

  /** Returns false when the code is already in use. */
  async open(): Promise<boolean> {
    if (await this.expiry()) return false;
    await this.erase();
    const expiresAt = Date.now() + LIFETIME_MS;
    await this.ctx.storage.put("expiresAt", expiresAt);
    await this.ctx.storage.setAlarm(Date.now() + EMPTY_GRACE_MS);
    return true;
  }

  /** The Worker has already authenticated the user and set these headers itself. */
  override async fetch(request: Request): Promise<Response> {
    const expiresAt = await this.expiry();
    if (!expiresAt) {
      await this.erase();
      return Response.json({ error: "not_found" }, { status: 404 });
    }
    const id = request.headers.get("x-user-id")!;
    const name = decodeURIComponent(request.headers.get("x-user-name")!);

    const previous = this.ctx.getWebSockets(id);
    const people = this.sockets();
    const others = people.filter(([, who]) => who.id !== id);
    if (others.length >= MAX_PEOPLE) return Response.json({ error: "room_full" }, { status: 409 });

    const { 0: client, 1: server } = new WebSocketPair();
    this.ctx.acceptWebSocket(server, [id]);
    server.serializeAttachment({ id, name, windowStart: 0, messages: 0 } satisfies Attachment);
    for (const socket of previous) close(socket, CLOSE_REPLACED, "replaced");

    const names = new Map(others.map(([, who]) => [who.id, who.name])).set(id, name);
    server.send(JSON.stringify({ t: "here", m: [...names] }));
    // One that was already closing has been, or will be, announced as gone.
    if (people.length === others.length) this.broadcast(id, { t: "join", u: id, n: name });
    await this.ctx.storage.setAlarm(expiresAt);
    return new Response(null, { status: 101, webSocket: client });
  }

  override async webSocketMessage(socket: WebSocket, data: string | ArrayBuffer): Promise<void> {
    const who = socket.deserializeAttachment() as Attachment;
    if (who.isGone) return;
    const now = Date.now();
    const isNewWindow = now - who.windowStart > WINDOW_MS;
    const messages = isNewWindow ? 1 : who.messages + 1;
    if (messages > MAX_MESSAGES_PER_WINDOW) {
      close(socket, CLOSE_POLICY, "too many messages");
      // Without waiting for the other end, which may never confirm.
      return this.left(socket);
    }
    socket.serializeAttachment({ ...who, windowStart: isNewWindow ? now : who.windowStart, messages });

    const message = typeof data === "string" && data.length <= MAX_MESSAGE_CHARS ? parseMessage(data) : null;
    // The sender is whoever owns the socket, whatever the message says.
    if (message) this.broadcast(who.id, { ...message, u: who.id });
  }

  override async webSocketClose(socket: WebSocket): Promise<void> {
    close(socket);
    await this.left(socket);
  }

  override async webSocketError(socket: WebSocket): Promise<void> {
    close(socket, CLOSE_BROKEN, "broken");
    await this.left(socket);
  }

  override async alarm(): Promise<void> {
    const expiresAt = await this.expiry();
    if (expiresAt && this.sockets().length) {
      await this.ctx.storage.setAlarm(expiresAt);
      return;
    }
    await this.erase();
  }

  private async erase(): Promise<void> {
    for (const socket of this.ctx.getWebSockets()) close(socket, CLOSE_EXPIRED, "expired");
    await this.ctx.storage.deleteAll();
  }

  private async left(socket: WebSocket): Promise<void> {
    const who = socket.deserializeAttachment() as Attachment;
    if (who.isGone) return;
    socket.serializeAttachment({ ...who, isGone: true } satisfies Attachment);
    const { id } = who;
    const others = this.sockets().filter(([other]) => other !== socket);
    if (!others.some(([, who]) => who.id === id)) this.broadcast(id, { t: "left", u: id });
    const expiresAt = others.length ? undefined : await this.expiry();
    if (expiresAt) await this.ctx.storage.setAlarm(Math.min(expiresAt, Date.now() + EMPTY_GRACE_MS));
  }

  /** Undefined when there is no room, also if its alarm has not erased it yet. */
  private async expiry(): Promise<number | undefined> {
    const expiresAt = await this.ctx.storage.get<number>("expiresAt");
    return expiresAt && expiresAt > Date.now() ? expiresAt : undefined;
  }

  private sockets(): [WebSocket, Attachment][] {
    return this.ctx
      .getWebSockets()
      .filter((socket) => socket.readyState === WebSocket.OPEN)
      .map((socket): [WebSocket, Attachment] => [socket, socket.deserializeAttachment() as Attachment])
      .filter(([, who]) => !who.isGone);
  }

  private broadcast(from: string, message: object): void {
    const text = JSON.stringify(message);
    for (const [socket, who] of this.sockets()) {
      if (who.id === from) continue;
      try {
        socket.send(text);
      } catch {
        // One broken connection must not keep the message from the rest.
        close(socket, CLOSE_BROKEN, "send failed");
        this.ctx.waitUntil(this.left(socket));
      }
    }
  }
}

/** Closing twice, or what is already broken, is not an error. */
function close(socket: WebSocket, code?: number, reason?: string): void {
  try {
    socket.close(code, reason);
  } catch {
    // Nothing left to close.
  }
}

function parseMessage(text: string) {
  try {
    return liveMessage.safeParse(JSON.parse(text)).data ?? null;
  } catch {
    return null;
  }
}
