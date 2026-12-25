"""Resolve profile and drawer fields from the checked-out ExteraGram sources."""
from pathlib import Path
import re

def install(root):
    profile=Path(root)/'ui/ProfileActivity.java'
    text=profile.read_text()
    marker='giftsView.post(() -> sofntDecor.bind(this, userId, getDialogId(), avatarImage, topView));'
    if 'sofntDecor.resolveAnchors =' not in text and marker in text:
        # The fields may not be assigned until the end of createView.
        text=re.sub(r'(?m)^        sofntDecor.statusAnchor = [^\n]+;\n?', '',text)
        bindings=[]
        for field,slot in (('onlineTextView','statusAnchor'),('statusTextView','statusAnchor'),
                           ('subtitleTextView','statusAnchor'),('nameTextView','nameAnchor'),
                           ('ratingView','ratingAnchor'),('listView','listAnchor')):
            if any('sofntDecor.'+slot+' =' in bind for bind in bindings): continue
            found=re.search(r'(?m)^    (?:private |public |protected |final |static |volatile |@Nullable )*(?:\w+\.)*(\w+)(\[\])?\s+'+field+r'\b',text)
            if not found or not found[1].endswith(('View','List','ListView')): continue
            expression='ProfileActivity.this.'+field
            if found[2]:
                expression=f'({expression}!=null && {expression}.length>1 ? {expression}[1] : null)'
            bindings.append('sofntDecor.'+slot+' = '+expression+';')
            if slot=='statusAnchor' and not found[2] and field+'.getExactWidth()' in text:
                bindings.append('sofntDecor.statusWidth = () -> '+expression+'.getExactWidth();')
            if field=='nameTextView'  and not found[2] and 'nameTextView.getExactWidth()' in text:
                bindings.append('sofntDecor.nameWidth = () -> ProfileActivity.this.nameTextView.getExactWidth();')
        if bindings:
            code='\n        sofntDecor.resolveAnchors = () -> {\n            '+'\n            '.join(bindings)+'\n        };\n'
            profile.write_text(text.replace(marker,marker+code))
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
        if 'sofntDrawer.drawBackdrop(' in src or 'sofntDrawer?.drawBackdrop(' in src: return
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
        typename="com.sofnt.messenger.ui.LookStrip"
        if java:
            insert='\n    private '+typename+' sofntDrawer;\n    { post(this::sofntDrawerBind); }\n    private void sofntDrawerBind() { sofntDrawer = '+target+'; }\n'
            method=r'\bvoid\s+dispatchDraw\s*\(\s*(?:final\s+)?(?:android\.graphics\.)?Canvas\s+(\w+)\s*\)\s*\{'
            paint='if (sofntDrawer != null) sofntDrawer.drawBackdrop(%s);'
            override='    @Override protected void dispatchDraw(android.graphics.Canvas canvas) { '+paint%'canvas'+' super.dispatchDraw(canvas); }\n'
        else:
            insert='\n    private var sofntDrawer: '+typename+'? = null\n    init { post { sofntDrawerBind() } }\n    private fun sofntDrawerBind() { sofntDrawer = '+target+' }\n'
            method=r'\bfun\s+dispatchDraw\s*\(\s*(\w+)\s*:\s*(?:android\.graphics\.)?Canvas\??\s*\)\s*\{'
            paint='sofntDrawer?.drawBackdrop(%s)'
            override='    override fun dispatchDraw(canvas: android.graphics.Canvas) { '+paint%'canvas'+'\n        super.dispatchDraw(canvas)\n    }\n'
        src=re.sub(r'\n    (?:\{ post\(this::sofntDrawerBind\); \}|init \{ post \{ sofntDrawerBind\(\) \} \})\n    private (?:void|fun) sofntDrawerBind\(\) \{ [^\n]+\}\n','',src)
        # Only patch the class itself, not a nested child's dispatchDraw.
        tail=src[match.end():]
        import profile_header
        code=profile_header._code(tail)
        found=None
        for candidate in re.finditer(method,code):
            previous=code[:candidate.start()]
            if previous.count('{')==previous.count('}'):
                found=candidate
                break
        if found:
            i=match.end()+found.end()
            src=src[:i]+'\n        '+paint%found[1]+'\n'+src[i:]
        else:
            insert+=override
        path.write_text(src[:match.end()]+insert+src[match.end():])
        print('SoFntGram: drawer badges attached to',path.name,match[1])
        return
    print('SoFntGram: no supported drawer header found. Candidates:',
          ', '.join(sorted({p.name for p in candidates})) or 'none')
