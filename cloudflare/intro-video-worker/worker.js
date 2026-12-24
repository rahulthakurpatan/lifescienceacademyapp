/**
 * Life Science Academy - private R2-backed intro video delivery.
 *
 * Bind the private R2 bucket as INTRO_VIDEO_BUCKET.
 * Keep the bucket's public access disabled.
 */
const OBJECT_KEY = "intro/current.mp4";

export default {
  async fetch(request, env) {
    const url = new URL(request.url);

    if (url.pathname !== "/intro.mp4" || !["GET", "HEAD"].includes(request.method)) {
      return new Response("Not found", { status: 404 });
    }

    const rangeHeaders = request.headers.has("If-Range")
      ? undefined
      : request.headers;

    let object;
    try {
      object = await env.INTRO_VIDEO_BUCKET.get(OBJECT_KEY, {
        range: rangeHeaders,
        onlyIf: request.headers,
      });
    } catch (error) {
      if (error instanceof Error && error.message.endsWith("(10039)")) {
        const head = await env.INTRO_VIDEO_BUCKET.head(OBJECT_KEY);
        if (!head) return new Response("Video not uploaded", { status: 404 });
        return new Response("Range not satisfiable", {
          status: 416,
          headers: { "Content-Range": `bytes */${head.size}`, "Accept-Ranges": "bytes" },
        });
      }
      throw error;
    }

    if (!object) return new Response("Video not uploaded", { status: 404 });

    const headers = new Headers();
    object.writeHttpMetadata(headers);
    headers.set("Content-Type", "video/mp4");
    headers.set("Accept-Ranges", "bytes");
    headers.set("ETag", object.httpEtag);
    // The object key is stable; avoid edge/client caches serving the previous video after replacement.
    headers.set("Cache-Control", "no-store");

    const range = object.range;
    if (
      range &&
      "offset" in range &&
      typeof range.offset === "number" &&
      typeof range.length === "number" &&
      range.length > 0 &&
      range.length < object.size
    ) {
      headers.set(
        "Content-Range",
        `bytes ${range.offset}-${range.offset + range.length - 1}/${object.size}`,
      );
      headers.set("Content-Length", String(range.length));
      return new Response(request.method === "HEAD" ? null : object.body, {
        status: 206,
        headers,
      });
    }

    headers.set("Content-Length", String(object.size));
    return new Response(request.method === "HEAD" ? null : object.body, {
      status: 200,
      headers,
    });
  },
};
