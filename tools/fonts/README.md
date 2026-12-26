# Fonts: Inter with Hebrew at iPhone's size

`app/src/main/res/font/inter_*.ttf` are Inter (OFL) with the Hebrew of Noto Sans Hebrew (OFL)
merged in, renamed "Photos Sans" as the OFL asks of modified fonts.

Why: measured on the iPhone recording, iPhone's Hebrew (SF Hebrew) and Noto Sans Hebrew have the
same proportions ("נשמרו" is 4.26 vs 4.25 times as wide as it is tall), but Noto's letters are
0.615 em tall and iPhone's 0.513 em. Android fell back to Noto at full size, so Hebrew came out
~20% larger than on iPhone and labels such as "נשמרו לאחרונה" broke onto two lines. Here the
Hebrew is scaled to 83.4%: a 15 sp label is 83.6 dp wide, iPhone's 84.5 dp.

Rebuild (from the original Inter files and Google Fonts' `ofl/notosanshebrew`):

    python3 tools/fonts/build_hebrew.py NotoSansHebrew[wdth,wght].ttf <dir with original inter_*.ttf> <out dir>
