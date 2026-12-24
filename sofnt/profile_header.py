"""Profile header and number rows in the pinned ExteraGram source after the overlay patches."""
from pathlib import Path
import re

UI = "com.sofnt.messenger.ui."
CALL = UI+"NumberSheet.also("


def replace_once(text, pattern, replacement, purpose, flags=0):
    changed, count = re.subn(pattern, replacement, text, flags=flags)
    if count != 1:
        raise ValueError(f"ProfileActivity: expected one {purpose}, found {count}")
    return changed


def phone_rows(src):
    if CALL in src:
        if src.count(CALL) != 2:
            raise ValueError('ProfileActivity: incomplete phone rows')
        return src

    # Leave every primary label, phone mask and divider in place. Only the
    # second argument (the caption) changes, and only if there are siblings.
    for field, primary, number, owner, visible in (
            ('shownPhone','text','phoneNumber','user.id',
             'user != null && phoneNumber != null && TextUtils.isEmpty(vcardPhone)'),
            ('shownNumber','value','shownNumber.text','user.id',
             'user != null && shownNumber != null && !shownNumber.isHidden()')):
        marker = 'DisplayResolver.Value ' + field + ' = null;'
        start = src.index(marker)
        call = re.search(r'detailCell\.setTextAndValue\(\s*'+primary+r'\s*,\s*([^;]+),\s*(true|false)\s*\);',src[start:])
        if not call or call.start()>3600:
            raise ValueError("ProfileActivity: missing phone caption for "+field)
        fallback = call.group(1)
        gate = visible+' && !StreamerMask.active() && !(ExteraConfig.getHidePhoneNumber() && user.id == UserConfig.getInstance(currentAccount).getClientUserId())'
        caption = (CALL+'ProfileActivity.this, ('+gate+') ? '+owner+' : 0L, '+
                   ('shownNumber == null ? null : ' if field=='shownNumber' else '')+
                   number+', '+fallback+', resourcesProvider)')
        src = src[:start+call.start(1)]+caption+src[start+call.end(1):]

    # Use the exact same multi-line TextDetailCell variant as usernames.
    pattern = r'(\belse if\s*\((?=[^{};]*position\s*==\s*phoneRow)(?=[^{};]*position\s*==\s*numberRow)[^{};]*\)\s*\{\s*)(return\s+VIEW_TYPE_TEXT_DETAIL\s*;)'
    if not re.search(pattern, src):
        # Some forks split the phone and settings cases. Insert the
        # override at the start of the adapter containing the phone branch.
        signature=r'\bint\s+getItemViewType\s*\(\s*(?:final\s+)?int\s+position\s*\)\s*\{'
        branches=[]
        for match in re.finditer(signature,src):
            body=src[match.end():].split('\n        }',1)[0]
            if 'phoneRow' in body and 'VIEW_TYPE_TEXT_DETAIL_MULTILINE' in body:
                branches.append(match.end())
        if len(branches)!=1:
            raise ValueError('ProfileActivity: cannot locate phone view type')
        i=branches[0]
        return src[:i]+'\n            if (position >= 0 && (position == phoneRow || position == numberRow)) return VIEW_TYPE_TEXT_DETAIL_MULTILINE;'+src[i:]
    return replace_once(src,pattern,
        lambda m:m[1]+'if (position == phoneRow || position == numberRow) return VIEW_TYPE_TEXT_DETAIL_MULTILINE;\n                '+m[2],
        'phone view type')


def header(src):
    if 'sofntDecor.drawBanner(' in src:
        return src
    # TopView can be as tall as the screen. Its own paint already knows where
    # the coloured area ends, including while switching to shared media.
    anchor='if ((sofntPattern != null || hasEmoji) && !capturing) {'
    before=src[:src.index(anchor)]
    draw=before[before.rfind('void onDraw('):]
    if re.search(r'\b(?:int|float)\s+y1\s*=',draw):
        bottom='y1'
    else:
        bounds=re.findall(r'canvas\.(?:drawRect|clipRect)\(\s*0\s*,\s*0\s*,\s*get(?:Measured)?Width\(\)\s*,\s*(\w+)\s*[,)]',draw)
        if not bounds:
            raise ValueError('ProfileActivity: unknown TopView paint bounds')
        bottom=bounds[-1]
    actions='ProfileActivity.this.getActionsExtraHeight()' if re.search(r'\bint\s+getActionsExtraHeight\(\s*\)',src) else '0'
    src=src.replace(anchor,'ProfileActivity.this.sofntDecor.drawBanner(canvas, getMeasuredWidth(), '+bottom+', '+actions+');\n                '+anchor,1)

    # Include the strip in the normal scroll and snap geometry. Action cells
    # keep their original height and stay pinned to the header's lower edge.
    method='getHeaderOnlyExtraHeight' if 'getHeaderOnlyExtraHeight()' in src else 'getHeaderExtraHeight'
    return replace_once(src, r'(private\s+int\s+'+method+r'\s*\(\s*\)\s*\{)',
        lambda m:m[1]+'''
        return sofntBaseHeaderHeight() + (sofntDecor == null ? 0 : sofntDecor.reserve(this, userId, getDialogId()));
    }

    private int sofntBaseHeaderHeight() {''','header height')


def install(root):
    path=Path(root)/'ui/ProfileActivity.java'
    original=path.read_text()
    updated=header(phone_rows(original))
    if updated!=original:
        path.write_text(updated)
