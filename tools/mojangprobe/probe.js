// A throwaway Worker: asks Mojang's session server what the relay asks, and reports exactly what came back.
export default {
  async fetch() {
    const out = {};
    for (const [k, url] of Object.entries({
      hasJoined: "https://sessionserver.mojang.com/session/minecraft/hasJoined?username=Notch&serverId=rainiumprobe",
      profile: "https://sessionserver.mojang.com/session/minecraft/profile/069a79f444e94726a5befca90e38aaf5",
    })) {
      try {
        const r = await fetch(url, { headers: { "user-agent": "Rainium-relay" } });
        const body = await r.text();
        out[k] = { status: r.status, server: r.headers.get("server"), cfRay: r.headers.get("cf-ray"), body: body.slice(0, 300) };
      } catch (e) {
        out[k] = { error: String(e) };
      }
    }
    return Response.json(out);
  },
};
