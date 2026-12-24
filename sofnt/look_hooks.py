"""Resolve profile and drawer fields from the checked-out ExteraGram sources."""
from pathlib import Path
import re

def install(root):
    profile=Path(root)/'ui/ProfileActivity.java'
    text=profile.read_text()
    marker='giftsView.post(() -> sofntDecor.bind(this, userId, getDialogId(), avatarImage, topView));'
    if 'sofntDecor.statusAnchor =' not in text:
        for name in ('onlineTextView','statusTextView','subtitleTextView'):
            field=re.search(r'(?m)^    (?:private |public |protected |final |static )*\w*TextView(\[\])?\s+'+name+r'\b',text)
            if field:
                expression=name+('[1]' if field.group(1) else '')
                if field.group(1):
                    expression=f'({name} != null && {name}.length > 1 ? {expression} : null)'
                text=text.replace(marker, marker+f'\n        sofntDecor.statusAnchor = {expression};')
                break
        profile.write_text(text)
    cells=list(Path(root).parent.parent.rglob('DrawerProfileCell.java'))
    for path in cells:
        src=path.read_text()
        if 'LookStrip.watchDrawer(' in src: continue
        cls=re.search(r'\bclass DrawerProfileCell\b[^{}]*\{',src)
        if not cls: continue
        avatar='null'
        for key in ('avatarImageView','avatarImage','avatarView'):
            if re.search(r'\b\w*ImageView\s+'+key+r'\b',src):
                avatar=key
                break
        # Run after construction so all fields have been initialised.
        insert='\n    { post(this::sofntDrawerBind); }\n    private void sofntDrawerBind() { com.sofnt.messenger.ui.LookStrip.watchDrawer(this, '+avatar+'); }\n'
        path.write_text(src[:cls.end()]+insert+src[cls.end():])
    if not cells: print('SoFntGram: DrawerProfileCell.java not present')
