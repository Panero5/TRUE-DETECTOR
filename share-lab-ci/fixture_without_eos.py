"""Remove only the EOS flag on a locally generated Ogg Opus test fixture."""
from pathlib import Path
import struct
import sys

p = Path(sys.argv[1])
a = bytearray(p.read_bytes())
assert a[:4] == b'OggS'
pre_skip = struct.unpack_from('<H', a, 27 + a[26] + 10)[0]
i = 0
while i < len(a):
    assert a[i:i+4] == b'OggS' and i+27 <= len(a)
    last = i
    n = a[i+26]
    i += 27+n+sum(a[i+27:i+27+n])
assert i == len(a) and a[last+5] & 4
assert struct.unpack_from('<Q',a,last+6)[0]-pre_skip >= 192000
a[last+5] &= ~4
a[last+22:last+26] = bytes(4)
crc = 0
for byte in a[last:]:
    crc ^= byte << 24
    for _ in range(8):
        crc = ((crc << 1) ^ (0x04c11db7 if crc & 0x80000000 else 0)) & 0xffffffff
struct.pack_into('<I', a, last+22, crc)
p.write_bytes(a)
print('FIXTURE_WITHOUT_EOS: complete pages, valid final granule, new CRC')
