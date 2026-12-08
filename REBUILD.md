# Rebuilding this tree from the bundle

The launcher source is **not in a network git remote**. This tree descends from a
bundle file, and the only copy of the work after that base is the patch series.

## Base

- Bundle: `arda-main-b26a159-d517337e.bundle`
- Base commit: `b26a159` — versionCode 143 / versionName 0.1.43

## Recipe

```bash
git clone arda-main-b26a159-d517337e.bundle arda
cd arda
git checkout b26a159
for p in 0001-*.patch 0002-*.patch 0003-*.patch 0004-*.patch 0005-*.patch \
         0006-*.patch 0007-*.patch 0008-*.patch 0009-*.patch 0010-*.patch \
         0011-0012-*.patch 0013-*.patch 0014-*.patch 0015-*.patch; do
  git am "$p" || break
done
```

Order matters and `0011-0012-*.patch` is a two-commit mbox that already contains
`0011`; do not apply the standalone `0011-*.patch` as well.

## Verified

Applying `0001`-`0014` to `b26a159` reproduces tree
`f94e164bfc64c08cd90b52c50d5a37e3d929949e`, which is the tree of the working
copy at commit `dc4ef7c`. Commit hashes differ because the committer identity
differs; the tree hash is the check that matters.

## Not compiled

Nothing in this series has been compiled on the machine that produced it — that
box cannot finish a Kotlin compile of the module inside its command ceiling.
`assembleDebug` in CI is the first compiler any of it will meet.

## This branch is not related to `launcher-v2`

`launcher-v2` on this same repo is the **old 0.1.36 tree** (head `3bba751`) and is
**not** this code's ancestor. This tree's history begins at `b26a159`, which
arrived as a bundle, not as a branch. Two branches in one repo are not
necessarily two points on one line; these two are unrelated.
