"""Makes a small 3-page PDF locked with a password, without PdfBox.

Standard security handler, revision 3 (RC4, 128-bit key), like many bank statements.
User password: test123. Owner password: owner456. Pure Python (hashlib only).
Usage: python -I make_locked_sample.py <output.pdf>
"""
import hashlib
import sys

PAD = bytes.fromhex("28BF4E5E4E758A4164004E56FFFA01082E2E00B6D0683E802F0CA9FE6453697A")
USER = b"test123"
OWNER = b"owner456"
KEY_BYTES = 16
PERMISSIONS = -4  # Everything allowed.
FILE_ID = hashlib.md5(b"PDF Banao locked sample").digest()


def rc4(key: bytes, data: bytes) -> bytes:
    s = list(range(256))
    j = 0
    for i in range(256):
        j = (j + s[i] + key[i % len(key)]) % 256
        s[i], s[j] = s[j], s[i]
    out = bytearray()
    i = j = 0
    for byte in data:
        i = (i + 1) % 256
        j = (j + s[i]) % 256
        s[i], s[j] = s[j], s[i]
        out.append(byte ^ s[(s[i] + s[j]) % 256])
    return bytes(out)


def padded(password: bytes) -> bytes:
    return (password + PAD)[:32]


def owner_value() -> bytes:  # Algorithm 3
    digest = hashlib.md5(padded(OWNER)).digest()
    for _ in range(50):
        digest = hashlib.md5(digest[:KEY_BYTES]).digest()
    key = digest[:KEY_BYTES]
    result = rc4(key, padded(USER))
    for i in range(1, 20):
        result = rc4(bytes(b ^ i for b in key), result)
    return result


def file_key(o_value: bytes) -> bytes:  # Algorithm 2
    md5 = hashlib.md5()
    md5.update(padded(USER))
    md5.update(o_value)
    md5.update((PERMISSIONS & 0xFFFFFFFF).to_bytes(4, "little"))
    md5.update(FILE_ID)
    digest = md5.digest()
    for _ in range(50):
        digest = hashlib.md5(digest[:KEY_BYTES]).digest()
    return digest[:KEY_BYTES]


def user_value(key: bytes) -> bytes:  # Algorithm 5
    result = rc4(key, hashlib.md5(PAD + FILE_ID).digest())
    for i in range(1, 20):
        result = rc4(bytes(b ^ i for b in key), result)
    return result + bytes(16)


def object_key(key: bytes, number: int, generation: int = 0) -> bytes:  # Algorithm 1
    data = key + number.to_bytes(3, "little") + generation.to_bytes(2, "little")
    return hashlib.md5(data).digest()[: min(KEY_BYTES + 5, 16)]


def main(path: str) -> None:
    o_value = owner_value()
    key = file_key(o_value)
    u_value = user_value(key)

    objects = {}
    pages = [4, 6, 8]
    objects[1] = b"<< /Type /Catalog /Pages 2 0 R >>"
    kids = b" ".join(b"%d 0 R" % n for n in pages)
    objects[2] = b"<< /Type /Pages /Kids [" + kids + b"] /Count 3 >>"
    objects[3] = b"<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>"
    for index, number in enumerate(pages):
        content = number + 1
        objects[number] = (
            b"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] "
            b"/Resources << /Font << /F1 3 0 R >> >> /Contents %d 0 R >>" % content
        )
        text = b"BT /F1 28 Tf 72 720 Td (Page %d of 3 - Bank statement) Tj ET" % (index + 1)
        encrypted = rc4(object_key(key, content), text)
        objects[content] = b"<< /Length %d >>\nstream\n" % len(encrypted) + encrypted + b"\nendstream"
    title = rc4(object_key(key, 10), b"Locked sample")
    # Each string in the Info dictionary is encrypted with the object's own key.
    producer = rc4(object_key(key, 10), b"make_locked_sample.py")
    objects[10] = (
        b"<< /Title <" + title.hex().encode() + b"> /Producer <" + producer.hex().encode() + b"> >>"
    )
    objects[11] = (
        b"<< /Filter /Standard /V 2 /R 3 /Length 128 /P %d /O <" % PERMISSIONS
        + o_value.hex().encode()
        + b"> /U <"
        + u_value.hex().encode()
        + b"> >>"
    )

    out = bytearray(b"%PDF-1.4\n%\xe2\xe3\xcf\xd3\n")
    offsets = {}
    for number in sorted(objects):
        offsets[number] = len(out)
        out += b"%d 0 obj\n" % number + objects[number] + b"\nendobj\n"
    xref = len(out)
    count = max(objects) + 1
    out += b"xref\n0 %d\n0000000000 65535 f \n" % count
    for number in range(1, count):
        out += b"%010d 00000 n \n" % offsets[number]
    file_id = FILE_ID.hex().encode()
    out += (
        b"trailer\n<< /Size %d /Root 1 0 R /Info 10 0 R /Encrypt 11 0 R /ID [<" % count
        + file_id
        + b"> <"
        + file_id
        + b">] >>\nstartxref\n%d\n%%%%EOF\n" % xref
    )
    with open(path, "wb") as f:
        f.write(out)
    print(path, len(out), "bytes")


if __name__ == "__main__":
    main(sys.argv[1])
