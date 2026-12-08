# BrainageLib icon

## The icon

`docs/icon/icon.png` is the current icon. Its SHA-256 is `c7c3092727db19dadb2a53aa8fc05efeccba3a584f0432ab8959655986ca6b78`.

## Making the icon

The icon is a headless Blender Cycles render. Its regeneration reads only brainage-lib-01-matched.py, author.py and sources/npc-addons-approved.blend. The committed output scene or metadata is kept when the render writes one. Files for rejected candidates, earlier icons, capture harnesses, verification runs and duplicate round-3 copies were removed because this render does not read them.

## Regenerating

```sh
cd docs/icon/provenance && nix shell nixpkgs#blender --command blender --background -noaudio --threads 2 --python-exit-code 1 --python brainage-lib-01-matched.py
```

Compare the regenerated pixels with the committed icon. Blender renders in this repository were run headless on CPU.
