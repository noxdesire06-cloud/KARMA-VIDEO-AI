# CPU benchmark decisions — 2026-12-15
## Disk parameter backend
Run 49563135360 completed successfully; job log reports 996 s wall time and 7068932 KiB peak RSS (6.74 GiB). Two actual 512x512 drawings, second conditioned on first. Artifact 16891294902, SHA256 cc7500ec45ca169a83a5070345429629199c488685e2f6edbe998cd99ec18dbf.
Earlier reference run 49548620133 reported 17m08s and 4.93 GiB in prior report. Exact runner equivalence and visual parity not established; no causal speed claim.
Decision: reject disk_weights=True as default for HP 4GB. Preserve optional implementation and evidence. Neither configuration meets physical RAM target. No promotion.
Next: evaluate existing identified quantized SD1.x candidate against full precision with unchanged resolution, steps, seed and prompts; visual comparison required before adoption. No silent quality downgrade.
Windows 8.1 compatibility, actual HP runtime, identity and motion quality remain unknown.
