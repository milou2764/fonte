#!/usr/bin/env python3
"""apk_cert : l'empreinte SHA-256 du certificat qui signe un APK (schémas v2, v3, v3.1).

Android n'accepte une mise à jour que si elle porte la même empreinte que l'app
installée. Sans dépendance : lit le bloc de signature de l'APK, sans apksigner.

Usage :
  apk_cert.py <fichier.apk>     affiche l'empreinte en hexadécimal majuscule

Pour l'app du téléphone : adb shell pm path com.fonte, adb pull de base.apk, puis ce script.
"""
import hashlib
import struct
import sys

MAGIC = b"APK Sig Block 42"
# Du plus récent au plus ancien : le premier trouvé est celui qu'Android vérifie.
SCHEMES = (0x1B93AD61, 0xF05368C0, 0x7109871A)  # v3.1, v3, v2


def length_prefixed(buf, off):
    n = struct.unpack_from("<I", buf, off)[0]
    return buf[off + 4:off + 4 + n], off + 4 + n


def first_certificate(data):
    eocd = data.rfind(b"PK\x05\x06")
    if eocd < 0:
        return None
    cd_offset = struct.unpack_from("<I", data, eocd + 16)[0]
    if data[cd_offset - 16:cd_offset] != MAGIC:
        return None
    block_size = struct.unpack_from("<Q", data, cd_offset - 24)[0]
    off, end, blocks = cd_offset - block_size, cd_offset - 24, {}
    while off < end:
        size, scheme = struct.unpack_from("<QI", data, off)
        blocks[scheme] = data[off + 12:off + 8 + size]
        off += 8 + size
    for scheme in SCHEMES:
        if scheme in blocks:
            signers, _ = length_prefixed(blocks[scheme], 0)
            signer, _ = length_prefixed(signers, 0)
            signed_data, _ = length_prefixed(signer, 0)
            _, off = length_prefixed(signed_data, 0)          # digests
            certificates, _ = length_prefixed(signed_data, off)
            certificate, _ = length_prefixed(certificates, 0)
            return certificate
    return None


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    with open(sys.argv[1], "rb") as f:
        certificate = first_certificate(f.read())
    if certificate is None:
        sys.exit(f"apk_cert : aucune signature v2/v3 dans {sys.argv[1]}")
    print(hashlib.sha256(certificate).hexdigest().upper())


if __name__ == "__main__":
    main()
