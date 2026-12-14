#!/usr/bin/env python3
"""
Публикация подписанного BIP-340 Schnorr манифеста обновления «Весёлый перекус» в Nostr-релеи.

Пример использования:
  python3 scripts/publish_release_nostr.py \
      --apk app/build/outputs/apk/release/app-release.apk \
      --version-code 2 \
      --version-name "1.1.0" \
      --url "https://example.com/Veselyy_Perekus_1.1.0.apk" \
      --changelog "Дизайн HeroUI и обновления через Nostr-релеи"
"""
import argparse
import base64
import hashlib
import json
import os
import pathlib
import secrets
import socket
import ssl
import struct
import time
from urllib.parse import urlparse

P = 0xFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFEFFFFFC2F
N = 0xFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFEBAAEDCE6AF48A03BBFD25E8CD0364141
Gx = 0x79BE667EF9DCBBAC55A06295CE870B07029BFCDB2DCE28D959F2815B16F81798
Gy = 0x483ADA7726A3C4655DA4FBFC0E1108A8FD17B448A68554199C47D08FFB10D4B8

DEFAULT_RELAYS = [
    "wss://relay.damus.io",
    "wss://nos.lol",
    "wss://relay.primal.net",
]
RELEASE_D_TAG = "razdeli-app-release-v1"
RELEASE_TOPIC_TAG = "razdeli-app-update-v1"


def padd(p1, p2):
    if p1 is None:
        return p2
    if p2 is None:
        return p1
    x1, y1 = p1
    x2, y2 = p2
    if x1 == x2 and y1 != y2:
        return None
    if x1 == x2:
        lam = (3 * x1 * x1 * pow(2 * y1, -1, P)) % P
    else:
        lam = ((y2 - y1) * pow(x2 - x1, -1, P)) % P
    x3 = (lam * lam - x1 - x2) % P
    y3 = (lam * (x1 - x3) - y1) % P
    return (x3, y3)


def pmul(p, k):
    r = None
    a = p
    while k:
        if k & 1:
            r = padd(r, a)
        a = padd(a, a)
        k >>= 1
    return r


def tagged_hash(tag: str, msg: bytes) -> bytes:
    th = hashlib.sha256(tag.encode()).digest()
    return hashlib.sha256(th + th + msg).digest()


def bip340_sign(msg32: bytes, sec32: bytes) -> tuple[str, str]:
    d0 = int.from_bytes(sec32, "big")
    px, py = pmul((Gx, Gy), d0)
    d = d0 if (py % 2 == 0) else (N - d0)
    px_b = px.to_bytes(32, "big")
    aux = secrets.token_bytes(32)
    t = bytes(a ^ b for a, b in zip(d.to_bytes(32, "big"), tagged_hash("BIP0340/aux", aux)))
    k0 = int.from_bytes(tagged_hash("BIP0340/nonce", t + px_b + msg32), "big") % N
    rx, ry = pmul((Gx, Gy), k0)
    k = k0 if (ry % 2 == 0) else (N - k0)
    rx_b = rx.to_bytes(32, "big")
    e = int.from_bytes(tagged_hash("BIP0340/challenge", rx_b + px_b + msg32), "big") % N
    s = (k + e * d) % N
    return px_b.hex(), (rx_b + s.to_bytes(32, "big")).hex()


def ws_publish(relay_url: str, frame_text: str) -> str:
    u = urlparse(relay_url)
    host = u.hostname
    port = u.port or (443 if u.scheme == "wss" else 80)
    path = u.path or "/"
    sock = socket.create_connection((host, port), timeout=6)
    if u.scheme == "wss":
        ctx = ssl.create_default_context()
        sock = ctx.wrap_socket(sock, server_hostname=host)
    key = base64.b64encode(secrets.token_bytes(16)).decode()
    req = (
        f"GET {path} HTTP/1.1\r\n"
        f"Host: {host}\r\n"
        f"Upgrade: websocket\r\n"
        f"Connection: Upgrade\r\n"
        f"Sec-WebSocket-Key: {key}\r\n"
        f"Sec-WebSocket-Version: 13\r\n\r\n"
    )
    sock.sendall(req.encode())
    hdr = b""
    while b"\r\n\r\n" not in hdr:
        hdr += sock.recv(1024)

    payload = frame_text.encode("utf-8")
    mask = secrets.token_bytes(4)
    header = bytearray([0x81])
    n = len(payload)
    if n < 126:
        header.append(0x80 | n)
    elif n < 65536:
        header.append(0x80 | 126)
        header.extend(struct.pack("!H", n))
    else:
        header.append(0x80 | 127)
        header.extend(struct.pack("!Q", n))
    header.extend(mask)
    masked = bytes(b ^ mask[i % 4] for i, b in enumerate(payload))
    sock.sendall(bytes(header) + masked)

    # Read 1 response frame (["OK", ...])
    first2 = sock.recv(2)
    plen = first2[1] & 0x7F
    if plen == 126:
        plen = struct.unpack("!H", sock.recv(2))[0]
    elif plen == 127:
        plen = struct.unpack("!Q", sock.recv(8))[0]
    resp = b""
    while len(resp) < plen:
        resp += sock.recv(plen - len(resp))
    sock.close()
    return resp.decode("utf-8", errors="replace")


def main():
    ap = argparse.ArgumentParser(description="Publish signed Razdeli APK release to Nostr relays")
    ap.add_argument("--apk", required=True, help="Path to signed APK file")
    ap.add_argument("--version-code", type=int, required=True)
    ap.add_argument("--version-name", required=True)
    ap.add_argument("--url", action="append", required=True, help="Direct download URL (can pass multiple)")
    ap.add_argument("--changelog", default="", help="Release notes")
    ap.add_argument(
        "--key-file",
        default=str(pathlib.Path.home() / ".config" / "razdeli" / "release_publisher.key"),
        help="Path to 64-hex secp256k1 private key",
    )
    ap.add_argument("--relay", action="append", default=None, help="Override Nostr relays")
    args = ap.parse_args()

    apk_path = pathlib.Path(args.apk)
    apk_bytes = apk_path.read_bytes()
    sha256 = hashlib.sha256(apk_bytes).hexdigest()
    sec32 = bytes.fromhex(pathlib.Path(args.key_file).read_text().strip())

    now = int(time.time())
    manifest = {
        "versionCode": args.version_code,
        "versionName": args.version_name,
        "changelog": args.changelog,
        "apkSha256": sha256,
        "apkSizeBytes": len(apk_bytes),
        "downloadUrls": args.url,
        "publishedAtSec": now,
    }
    content = json.dumps(manifest, ensure_ascii=False, separators=(",", ":"))
    tags = [
        ["d", RELEASE_D_TAG],
        ["t", RELEASE_TOPIC_TAG],
        ["v", str(args.version_code)],
    ]
    d0 = int.from_bytes(sec32, "big")
    px, _ = pmul((Gx, Gy), d0)
    pubkey = px.to_bytes(32, "big").hex()

    canonical = json.dumps([0, pubkey, now, 30078, tags, content], ensure_ascii=False, separators=(",", ":"))
    ev_id = hashlib.sha256(canonical.encode("utf-8")).digest()
    pub_check, sig_hex = bip340_sign(ev_id, sec32)
    assert pub_check == pubkey

    event = {
        "id": ev_id.hex(),
        "pubkey": pubkey,
        "created_at": now,
        "kind": 30078,
        "tags": tags,
        "content": content,
        "sig": sig_hex,
    }
    frame = json.dumps(["EVENT", event], ensure_ascii=False, separators=(",", ":"))

    print(f"Publisher pubkey: {pubkey}")
    print(f"APK SHA-256:      {sha256} ({len(apk_bytes)} bytes)")
    relays = args.relay or DEFAULT_RELAYS
    for r in relays:
        try:
            ans = ws_publish(r, frame)
            print(f"  {r} -> {ans}")
        except Exception as e:
            print(f"  {r} -> ERROR: {e}")


if __name__ == "__main__":
    main()
