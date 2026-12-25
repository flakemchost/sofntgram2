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
    sources=Path(root).parent.parent
    paths=[sources]
    if sources.name=='java' and (sources.parent/'kotlin').is_dir():
        paths.append(sources.parent/'kotlin')
    candidates=[]
    for directory in paths:
        for path in directory.rglob('*'):
            if path.suffix not in ('.java','.kt'): continue
            if not re.search(r'Drawer|SideMenu|NavigationHeader',path.stem,re.I): continue
            candidates.append(path)
    for path in sorted(candidates,key=lambda p:(p.stem!='DrawerProfileCell',str(p))):
        src=path.read_text()
        if 'LookStrip.watchDrawer(' in src: return
        match=re.search(
            r'\bclass\s+((?:Drawer|SideMenu)(?:Profile|Header)(?:Cell|View)?|NavigationHeaderView)\b'
            r'[^{};]*?(?:extends\s+|:\s*)(?:[\w.]+\.)?'
            r'(?:FrameLayout|LinearLayout|RelativeLayout|ViewGroup|ConstraintLayout)\b[^{};]*\{',src)
        if not match: continue
        java=path.suffix=='.java'
        avatar='null'
        for key in ('avatarImageView','avatarImage','avatarView'):
            declaration=(r'\b\w*ImageView\s+'+key+r'\b' if java else
                         r'\b(?:val|var)\s+'+key+r'\s*(?::|=)\s*\w*ImageView\b')
            if re.search(declaration,src[match.end():]):
                avatar=key
                break
        target='com.sofnt.messenger.ui.LookStrip.watchDrawer(this, '+avatar+')'
        # Schedule after inflation. Access fields from a method rather than
        # reading properties before the constructor assigns them.
        if java:
            insert='\n    { post(this::sofntDrawerBind); }\n    private void sofntDrawerBind() { '+target+'; }\n'
        else:
            insert='\n    init { post { sofntDrawerBind() } }\n    private fun sofntDrawerBind() { '+target+' }\n'
        path.write_text(src[:match.end()]+insert+src[match.end():])
        print('SoFntGram: drawer badges attached to',path.name,match[1])
        return
    print('SoFntGram: no supported drawer header found. Candidates:',
          ', '.join(sorted({p.name for p in candidates})) or 'none')
