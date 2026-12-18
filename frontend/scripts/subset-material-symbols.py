"""Build the pinned Material Symbols WOFF2, retaining aliases of selected glyphs."""
from hashlib import sha256
from io import BytesIO
from pathlib import Path
from subprocess import check_output
import sys

from fontTools import subset
from fontTools.ttLib import TTFont

HERE = Path(__file__).resolve().parent
SOURCE = 'frontend/public/fonts/material-symbols-outlined.woff2'
FONT = 'frontend/src/assets/fonts/material-symbols-outlined.woff2'
REV = '4041200ba750ead60907851ef8deb9d75a284114'
SHA = '9361e35d3dfea5b0891aed81c1c1ccac423cf0f5288d9a44a0459f2a50d7eb01'


def ligature_tables(font):
    for lookup in font['GSUB'].table.LookupList.Lookup:
        for table in lookup.SubTable:
            sub = getattr(table, 'ExtSubTable', table)
            if hasattr(sub, 'ligatures'):
                yield sub


def rules(font):
    chars = {glyph: chr(code) for code, glyph in font.getBestCmap().items() if code < 128}
    return {''.join(chars[g] for g in [first, *rule.Component]): rule.LigGlyph
            for table in ligature_tables(font) for first, entries in table.ligatures.items()
            for rule in entries}


def build(source, names):
    if sha256(source).hexdigest() != SHA:
        raise ValueError('Unexpected source font SHA-256')
    font = TTFont(BytesIO(source), recalcTimestamp=False)
    original = rules(font)
    if missing := names - original.keys():
        raise ValueError(f'Unknown Material Symbols: {sorted(missing)}')
    keep = {original[name] for name in names}
    # Subsetting ASCII alone would retain all ligatures made from those letters.
    for table in ligature_tables(font):
        table.ligatures = {first: selected for first, entries in table.ligatures.items()
                           if (selected := [rule for rule in entries if rule.LigGlyph in keep])}
    options = subset.Options(glyph_names=True, name_IDs=['*'], name_languages=['*'],
                             layout_features=['*'], notdef_outline=True)
    subsetter = subset.Subsetter(options=options)
    subsetter.populate(unicodes=[c for c in font.getBestCmap() if c < 128], glyphs=keep)
    subsetter.subset(font)
    out = BytesIO()
    font.save(out)
    actual = rules(TTFont(BytesIO(out.getvalue())))
    expected = {name: glyph for name, glyph in original.items() if glyph in keep}
    if actual != expected:
        raise ValueError('Ligatures changed while encoding WOFF2')
    print(f'{len(names)} selected, {len(actual)} including aliases, {len(out.getvalue())} bytes')
    return out.getvalue()


if __name__ == '__main__':
    source = check_output(['git', 'show', f'{REV}:{SOURCE}'], cwd=HERE)
    names = set((HERE / 'material-symbols.txt').read_text(encoding='utf-8').split())
    target = Path(sys.argv[1]) if len(sys.argv) > 1 else HERE.parents[1] / FONT
    target.write_bytes(build(source, names))
