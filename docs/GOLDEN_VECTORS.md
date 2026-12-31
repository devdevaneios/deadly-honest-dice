# Golden Vectors — Deadly Loudmouth Dice (provably-fair d6)

These vectors are the **regression gate** and the **outsider's proof** for the
canonical SHA-256 dice contract. The values here, the constants in
`core/src/test/java/com/app/deadlyloudmouthdice/ProvablyFairRNGTest.kt`, and the
output of an independent SHA-256 tool (`sha256sum`) **must all agree byte-for-byte**.

You do not have to trust the app's own check. Recompute any row, or any roll of
yours, with the recipe below. What a match proves, and what it does not, is in the
[README](../README.md#what-a-match-proves).

## Canonical byte layout

Everything is hashed as a **UTF-8 string** — never raw/decoded seed bytes.

- **Commitment hash (shown before the roll):**
  `serverSeedHash = SHA-256( utf8( serverSeedHex ) )`
- **Roll hash:**
  `rollHash = SHA-256( utf8( serverSeedHex ‖ clientSeedHex ‖ decimalAscii(nonce) ) )`
  - **No delimiter** between fields.
  - `serverSeedHex` and `clientSeedHex` are each **exactly 64 lowercase hex chars**.
  - `nonce` is base-10 ASCII (e.g. `42`) and is **always last** (variable length).
- **Face:** `face = ( int(rollHash[0:8], 16) % 6 ) + 1` (first 8 hex chars = 32 bits).

**Why no delimiter is unambiguous:** because the two seeds are fixed at 64 hex
chars each and the nonce is variable-length last, a parser can split
deterministically: `[0,64)` = serverSeed, `[64,128)` = clientSeed, `[128,)` = nonce.
This 64-hex invariant is load-bearing — it is enforced in code with
a `require` on `[0-9a-f]{64}`. Motion entropy mixed into the clientSeed is
hashed down to exactly 64 hex for the same reason.

## The 8 golden vectors

All computed with real SHA-256; faces 1–6 each appear at least once, and vectors
#7/#8 use multi-digit nonces (42, 1000) to catch any padding/delimiter regression.

| # | serverSeed | clientSeed | nonce | serverSeedHash | rollHash | value |
|---|-----------|-----------|-------|----------------|----------|-------|
| 1 | `29860f4118e6c5711e30d801f697349dbf970cd9d68b1b8ca342995586fb0b89` | `66c4d728fb28e09b8972593b421181c727d921eb3162bbbfb7d6eca704911402` | 2 | `4dfe40911c09957257067de7b12913fa8a20265e11959e50a4fe59d2bca08c75` | `e5a439fc9e4a3582aa12236f7d43516d2dd4a76ddf67f1f03c02f9990f687fcd` | 1 |
| 2 | `d948fa5bebb8ba590b14f7d36f9a0a5ebabc71f2e1356ceaf0cdd2d36f5941f8` | `1eb53dccef37664d968a5f7ad7cf424dc67f42b6845295c32c62b9ae53da4894` | 5 | `09f530740e9a21910df9da5b5ab113e4ce2739840b353a26da615831208493de` | `04711111bd99cec7dbe1d57a0b5fa0a89527f142145acd3e5a5ed2c39cb8e7fb` | 2 |
| 3 | `3444b6d12991fb9df0e3c4001daa7da3550e9b606152d2b81bb9a388d218cb69` | `45ad879eb170556a4e252ef1c680d2e9a19ca8a0e5a6a4a8a26f0b911ad4ef21` | 4 | `21aff97ec8aa5f099d1cba16e17b9198f5e8be35ecf9bc74b41aaaca37dc7d50` | `b0590aea19dfcf048d6931047e0b689cfc7fd61daff13b8d09a2a37edc106d0c` | 3 |
| 4 | `e925e0d1710785064595478f7b431b442f52af1c55875a99db0ea9656d0e9cda` | `16c2885525297d1180848aeac75b8fbddaf5e28db93c81cd95b65cf4fd93f906` | 0 | `4256be8001f33394a979b93f7ff6bac294f11941c32c5012f44efe138f70d3c7` | `b5427ed712f6f245585fd1cf695535c1cbaf72970da27b5a05f77903d08427b2` | 4 |
| 5 | `44822b34a1664ac095cbef63afbbb350471ac23f0b2b98dd43f6154eb18e9ed5` | `0a425daf3ea3928d43523f06c24f10f0a93a0a4fa9c74023f6b83d957793069b` | 8 | `1acafb3230c65589e5019132ba86d91feb5145681b54ffa32d7d0f6b9ea19428` | `c00ec88437bbc7963cb13c9da174df7cc7658d4d74b4ace6c46ecf755a2d1af8` | 5 |
| 6 | `6128ec22a306875bfd03fe6cfc3686205c2abfddcf4cc29b7d47a4f813d7134a` | `d2a753150e076f9b1b6400118d79d5f41c2617bba6df1064d4c41991fb92d7a9` | 7 | `c634ca4f09cfff848fd87f5ac8e80d0f468b0b56935eec854ca85c748e1259a9` | `9cd95539ea7f4d487120c74bf482ed4d1a951b095145643ffb98635f85bb57d0` | 6 |
| 7 | `2c5f6d3108c370a0cb06ad155b8f227a010f806d669325756dcf814f69a92194` | `f41f75dabe55b91765e43da7ebcf2a82af4ab8d2afb344f3d7cd3f08682075bb` | 42 | `5a3d4f46ffea9475a34a81a6e6663c595abe7030494b8af9d3c16c68dbcc54ef` | `d33aeeaa53c3aed6a6697116993c3a8c0a1b2c1383a11b34c8508a2ea516237a` | 3 |
| 8 | `b7b5fab0aa24eaa869364c0b01a3e09b396a813c5ae93ac3332ecaa59a81ad78` | `74bb8c00b01c910bb950693bc9d761a9a5f10c20c988f6c89bf6e1550d98b927` | 1000 | `a16af151bdbb7a806ab8d827805923d2b8d02d3dff781b27a6d4cfc050c6e938` | `06014225a257cf89cf162eac1da2ad9720cc83b751070f88c014309752542fe0` | 6 |

## Modulo bias (documented, not rejection sampling)

The face is derived by taking the first **32 bits** (8 hex chars) of the roll hash
modulo 6. Because `2^32 = 4_294_967_296` and `2^32 mod 6 = 4`, the outcomes are
very slightly non-uniform:

- Over `[0, 2^32)`: faces **1–4** occur 715,827,883 times each; faces **5–6** occur
  715,827,882 times each.
- Relative deviation from the ideal 1/6:
  - **faces 1–4: +4.7e-10** (over-represented)
  - **faces 5–6: −9.3e-10** (under-represented) — **worst-case magnitude 9.3e-10**

This is **statistically undetectable** (< 1e-9) and fully deterministic. It is an
accepted, documented trade-off. **Do not narrow the 32-bit slice or add a d20
without switching to rejection sampling** — the bias grows as the slice narrows or
the number of faces increases.

## External verification recipe

Reproduce any row on your own machine with a standard SHA-256 tool. **Use
`printf '%s'`, never `echo`** — `echo` appends a trailing newline and changes the
hash (you would get a different digest and wrongly conclude the app lies).

```bash
# Pick a row (example: vector #7, nonce 42)
serverSeed=2c5f6d3108c370a0cb06ad155b8f227a010f806d669325756dcf814f69a92194
clientSeed=f41f75dabe55b91765e43da7ebcf2a82af4ab8d2afb344f3d7cd3f08682075bb
nonce=42

# 1) Commitment hash  → must equal the serverSeedHash column
printf '%s' "$serverSeed" | sha256sum
# 5a3d4f46ffea9475a34a81a6e6663c595abe7030494b8af9d3c16c68dbcc54ef

# 2) Roll hash  → must equal the rollHash column
printf '%s' "${serverSeed}${clientSeed}${nonce}" | sha256sum
# d33aeeaa53c3aed6a6697116993c3a8c0a1b2c1383a11b34c8508a2ea516237a

# 3) Face  → first 8 hex of rollHash, % 6 + 1
#    0xd33aeeaa = 3543817898 ; 3543817898 % 6 + 1 = 3   (matches the value column)
```

If both hashes match, the revealed secret is the one that was sealed, and the face
follows from the three revealed values. For a roll of your own, compare with the
seal you noted **before** rolling, not with the one shown afterwards.

## Note on `quipIdx`

Characters **[8,16)** of the same `rollHash` are **reserved** for the humour
quip (`quipIndex(rollHash, total) = int(rollHash[8:16], 16) % total`). They are
**not** consumed by the die value and require **no second SHA-256** — the quip reuses
the hash the roll already produced. The app keeps 3 phrases per face: the face
picks the group and `quipIndex(rollHash, 3)` picks the phrase inside it.
