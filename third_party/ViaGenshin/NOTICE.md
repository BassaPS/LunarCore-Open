# ViaGenshin EC2B attribution

Ec2b.java is a Java adaptation of the EC2B transform and protocol constants from ViaGenshin via this workspace's independently tested Rust adaptation. This file is Apache-2.0 licensed. The complete license is retained in LICENSE.

- Original module: github.com/Jx2f/ViaGenshin.
- Inspected source: https://github.com/nonobject14514/ViaGenshin
- Pinned revision: 0861525f0e7cf8b91617c8a3ae8f5e1036306d64.
- Original files: pkg/crypto/ec2b/ec2b.go and magic.go.
- Original contributor: Jack (R46bit), as recorded in the retained Rust provenance.
- This port: fixed-size Java arrays, strict codec, caller-supplied material, compact folded round keys, arithmetic inverse MixColumns. MT19937-64 is provided by Mt19937_64.java. Dispatch words are little endian; session words are big endian.
- No M7H key material, account secrets or production client keys are included.
- Fixed synthetic Go oracle vectors and independent C++ MT19937-64 vectors are reused for verification. See SOURCE.json for retained-source identities.
