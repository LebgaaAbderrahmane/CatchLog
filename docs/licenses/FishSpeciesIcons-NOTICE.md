# Fish species icon assets

The 28 WebP species icons now live in `app/src/main/res/drawable-nodpi/`.
They were added in PR #64 (commit `14677ec`, author `Fellah73`) as 512 px
files under `res/drawable/`, then this follow-up moved them to `nodpi` and
resized them to a maximum edge of 192 px to avoid density upscaling:

`anchois`, `anguille`, `barracudas`, `bonite`, `calamar`, `crabe`,
`crevette`, `dorade`, `espadon`, `flet`, `hareng`, `homard`, `lotte`,
`loup_de_mer`, `mahi_mahi`, `maquereau`, `merlan`, `merlu`, `moule`,
`poulpe`, `raies`, `rouget`, `sardine`, `saumon`, `thon`, `truite`,
`turbot`, `vivaneau_rouge` (all `.webp`).

## Provenance status

- **Source / original artwork:** not recorded in the commit, PR description,
  or repository.
- **License / permission:** not recorded.
- **File details:** maximum edge 192 px (one 192 × 173), WebP with alpha,
  about 225 KiB total; `drawable-nodpi` prevents the Android framework from
  upscaling the bitmaps on high-density screens.
- **Use restriction until resolved:** development/demo builds only. Before a
  public or store distribution, the contributor or project owner must record
  the source and redistribution license, or replace these icons with
  original/CC0-compatible artwork.
