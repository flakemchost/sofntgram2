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


# Keep offsets stable while ignoring delimiters inside strings and comments.
_NON_CODE = re.compile(
    r'//[^\n]*|/\*.*?\*/|"""[\s\S]*?"""|"(?:\\.|[^"\\])*"|\x27(?:\\.|[^\x27\\])*\x27',
    re.S,
)


def _code(source):
    return _NON_CODE.sub(lambda match: ' ' * len(match[0]), source)


def _scope_end(code, start):
    depth = 0
    for match in re.finditer(r'[{}]', code[start:]):
        if match[0] == '{':
            depth += 1
        elif depth:
            depth -= 1
        else:
            return start + match.start()
    raise ValueError('ProfileActivity: unterminated phone binding block')


def _arguments(code, opening):
    """Top-level arguments of one Java call, with source offsets."""
    start = opening + 1
    result, stack = [], []
    for token in re.finditer(r'[(){}\[\],]', code[start:]):
        i = opening + 1 + token.start()
        ch = token[0]
        if ch in '([{':
            stack.append(ch)
        elif ch == ',' and not stack:
            result.append((start, i))
            start = i + 1
        elif ch == ')' and not stack:
            return result + [(start, i)]
        elif ch != ',':
            if not stack or '([{'.index(stack.pop()) != ')]}'.index(ch):
                break
    raise ValueError('ProfileActivity: malformed detail cell call')


def _bind_caption(src, field):
    code = _code(src)
    declarations = list(re.finditer(r'\bDisplayResolver\s*\.\s*Value\s+' + field + r'\s*=\s*null\s*;',code))
    if len(declarations) != 1:
        raise ValueError(f'ProfileActivity: expected one declaration of {field}, got {len(declarations)}')
    start = declarations[0].end()
    end = _scope_end(code, start)
    profile = field == 'shownPhone'
    number = 'phoneNumber' if profile else 'shownNumber == null ? null : shownNumber.text'
    visible = ('phoneNumber != null && TextUtils.isEmpty(vcardPhone)' if profile
               else 'shownNumber != null && !shownNumber.isHidden()')
    gate = ('user != null && '+visible+' && !StreamerMask.active() && '
            '!(ExteraConfig.getHidePhoneNumber() && user.id == UserConfig.getInstance(currentAccount).getClientUserId())')
    prefix = CALL+'ProfileActivity.this, ('+gate+') ? user.id : 0L, '+number+', '
    calls = list(re.finditer(r'\bdetailCell\s*\.\s*setTextAndValue\s*\(', code[start:end]))
    if len(calls) == 1:
        args = _arguments(code, start + calls[0].end() - 1)
        if len(args) >= 2:
            # Keep styled primary text, trailing flags, overloads and dividers.
            left,right = args[1]
            left += len(src[left:right])-len(src[left:right].lstrip())
            return src[:left]+prefix+src[left:right]+', resourcesProvider)'+src[right:]

    # A fork can use separate setters or several conditional calls. Keep all
    # native calls; update only the value view when there are active aliases.
    caption = 'sofntAlso'+field[0].upper()+field[1:]
    indent = re.search(r'[ \t]*$',src[:end])[0]
    line = indent+'    '
    hook = (f'    final CharSequence {caption} = {prefix}null, resourcesProvider);\n'
            f'{line}if ({caption} != null) detailCell.valueTextView.setText({caption});\n{indent}')
    print(f'SoFntGram: {field} uses valueTextView caption binding ({len(calls)} setters)')
    return src[:end]+hook+src[end:]


def phone_rows(src):
    if CALL in src:
        if src.count(CALL) != 2:
            raise ValueError('ProfileActivity: incomplete phone rows')
        return src

    for field in ('shownPhone','shownNumber'):
        src = _bind_caption(src,field)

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
    src=re.sub(r'(\bnameTextView(?:\[\w+\])?\.set(?:ScrollNonFitText|EllipsizeByGradient)\()\s*true\s*\)',r'\1false)',src)
    # Include the native right drawables in the measured line, and keep some
    # air between a long name and the gift hint or toolbar controls.
    src=src.replace('int maxOnlineWidth = startWidth != 0 ? startWidth : viewWidth - AndroidUtilities.dp(18) * 2;',
        'int maxOnlineWidth = startWidth != 0 ? startWidth : Math.max(AndroidUtilities.dp(48), viewWidth - AndroidUtilities.dp(26) * 2);')
    src=src.replace('nameX = listView.getMeasuredWidth() / 2f - (params.leftMargin + nameTextView.getExactWidth() * nameScale',
        'nameX = listView.getMeasuredWidth() / 2f - (params.leftMargin + Math.min(nameTextView.getExactWidth(), params.width > 0 ? params.width : nameTextView.getExactWidth()) * nameScale')
    if 'calculateHeaderExtraDiff()' in src and 'sofntDecor.frameInset()' not in src:
        src=re.sub(r'(\b(?:nameY|onlineY|targetNameY|targetOnlineY)\s*=\s*avatarBottom)(?=\s*\+)',
            r'\1 + (sofntDecor == null ? 0 : sofntDecor.frameInset() * calculateHeaderExtraDiff())',src)
    # A tall header can exceed the usual square full-photo target.
    src=src.replace('/ (listView.getMeasuredWidth() - newTop - getHeaderOnlyExtraHeight())',
                    '/ Math.max(1, listView.getMeasuredWidth() - newTop - getHeaderOnlyExtraHeight())')
    if 'sofntDecor.drawBanner(' in src:
        return _enhance_header(src)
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
    src=replace_once(src, r'(private\s+int\s+'+method+r'\s*\(\s*\)\s*\{)',
        lambda m:m[1]+'''
        return sofntBaseHeaderHeight() + (sofntDecor == null ? 0 : sofntDecor.reserve(this, userId, getDialogId()));
    }

    private int sofntBaseHeaderHeight() {''','header height')


    return _enhance_header(src)


def _enhance_header(src):
    anchor='                if ((sofntPattern != null || hasEmoji) && !capturing) {'
    if 'sofntDecor.hidePattern()' not in src and anchor in src:
        i=src.index(anchor)
        j=_scope_end(_code(src),i+len(anchor))
        # Leave the original condition intact for repeat runs of profile_gifts.
        src=src[:i]+'                if (!ProfileActivity.this.sofntDecor.hidePattern()) {\n'+src[i:j+1]+'\n                }'+src[j+1:]
    actions='getActionsExtraHeight()' if re.search(r'\bint\s+getActionsExtraHeight\(\s*\)',src) else '0'
    base='sofntBaseHeaderHeight() + (sofntDecor == null ? 0 : sofntDecor.reserve(this, userId, getDialogId()));'
    return src.replace('return '+base,'int height = '+base+'\n        return height + (sofntDecor == null ? 0 : sofntDecor.bannerPadding(height, '+actions+'));')


def install(root):
    path=Path(root)/'ui/ProfileActivity.java'
    original=path.read_text()
    updated=header(phone_rows(original))
    if updated!=original:
        path.write_text(updated)
