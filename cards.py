"""Self-contained invitation artwork. All dimensions are in a 720 by 480 viewBox."""
import random
import re
import unicodedata as ud
from html import escape
from xml.etree import ElementTree as ET

DEFAULT = "周六的河畔读书会"
NS = "http://www.w3.org/2000/svg"
SONG = "Songti SC, STSong, Noto Serif CJK SC, Source Han Serif SC, SimSun, serif"
SANS = "Arial, PingFang SC, Microsoft YaHei, Noto Sans CJK SC, sans-serif"


def _clean(value):
    # Substitute XML 1.0 exclusions before serialization. Keep spaces and newlines.
    return re.sub(r'[\x00-\x08\x0b\x0c\x0e-\x1f\ud800-\udfff\ufffe\uffff]', '�', value)


def _clusters(value):
    groups = []
    for c in value:
        if groups and (ud.category(c) in ('Mn', 'Mc', 'Me') or c == '\u200d'
                       or groups[-1].endswith('\u200d') or 0x1f3fb <= ord(c) <= 0x1f3ff
                       or (0x1f1e6 <= ord(c) <= 0x1f1ff and len(groups[-1]) == 1
                           and 0x1f1e6 <= ord(groups[-1]) <= 0x1f1ff)):
            groups[-1] += c
        else:
            groups.append(c)
    return groups


def _units(group):
    c = group[0]
    if '\ufe0f' in group or ord(c) >= 0x1f000:
        return 1.24
    if c.isspace():
        return 0.4 if c != '\u3000' else 1.05
    if c in '.,:;!|iIl\'’':
        return .43
    if c in 'MWmw@#%&' or not c.isascii():
        return 1.05
    return .8 if c.isupper() else .68


def _width(value):
    return sum(map(_units, _clusters(value)))


def _wrap(value, limit):
    parts, rows = _clusters(value), []
    while parts:
        count, used = 0, 0
        for group in parts:
            if count and used + _units(group) > limit:
                break
            count += 1
            used += _units(group)
        if count < len(parts):
            # Prefer an earlier word boundary if it won't leave a short line.
            for i in range(count, max(1, int(.65 * count)), -1):
                if parts[i-1].isspace():
                    count = i
                    break
            if count > 1 and (parts[count][0] in '。，、；：！？）】》〉”’…,.!?:;)]}'
                                 or parts[count-1][0] in '（【《〈“‘([{'):
                count -= 1
        rows.append(''.join(parts[:count]))
        del parts[:count]
    return rows


def _txt(value, x, y, size, color, font=SANS, weight=500, center=False, role='label'):
    content = escape(value).replace('\r', '&#13;').replace('\n', '&#10;')
    anchor = 'middle' if center else 'start'
    return (f'<text data-role="{role}" x="{x:g}" y="{y:g}" font-size="{size:g}" '
            f'font-family="{font}" font-weight="{weight}" text-anchor="{anchor}" '
            f'fill="{color}" xml:space="preserve">{content}</text>')


def _title(value, x, y, width, height, cap, color, font=SONG, weight=700, center=False):
    for size in range(cap, 7, -1):
        rows = _wrap(value, width / size)
        leading = size * 1.33
        if size * 1.2 + leading * (len(rows) - 1) <= height:
            break
    base = y + height / 2 + .34 * size - (len(rows)-1) * leading / 2
    return ''.join(_txt(row, x, base + i*leading, size, color, font, weight, center, 'goal')
                   for i, row in enumerate(rows))


def _path(d, color, attrs=''):
    return f'<path d="{d}" fill="{color}" {attrs}/>'


def _line(d, color, width=1):
    return _path(d, 'none', f'stroke="{color}" stroke-width="{width}"')


def _dot(x, y, r, color):
    return f'<circle cx="{x:g}" cy="{y:g}" r="{r:g}" fill="{color}"/>'


def _box(x, y, w, h, color):
    return f'<rect x="{x}" y="{y}" width="{w}" height="{h}" fill="{color}"/>'


def _tree(x, y, height, color):
    s = height / 100
    return (f'<g transform="translate({x} {y}) scale({s:g})">'
            + _path('M-2 0L-1 -20L-20 -16L-10 -29L-17 -26L-8 -41L-14 -39L-6 -56L-10 -54L-4 -70L-6 -68L0 -100L6 -68L4 -70L10 -54L6 -56L14 -39L8 -41L17 -26L10 -29L20 -16L1 -20L2 0Z', color)
            + '</g>')


def _book():
    return '''<g transform="translate(406 365) rotate(-6)">
<path fill="#142f31" d="M-121 33L-12 67L118 33L75 -4L-83 -9Z"/>
<path fill="#ab472e" d="M-119 26L-5 59L116 31L83 -4L-89 -8Z"/>
<path fill="#d6a668" d="M-112 25Q-71 20 -4 55Q50 27 111 29L80 -9L-86 -12Z"/>
<path fill="#ffeecc" d="M-111 20Q-50 21 -5 51L0 -1Q-42 -28 -82 -15Z"/>
<path fill="#f3cf91" d="M-5 51Q40 23 108 24L78 -9Q38 -17 0 -1Z"/>
<path fill="#fff2cd" d="M-5 51Q34 20 102 20L72 -15Q33 -20 0 -1Z"/>
<path fill="none" stroke="#b88353" stroke-width="1.5" d="M-7 50L0 -1M-105 25Q-55 25 -7 54M0 52Q53 23 109 26"/>
<path fill="#cb5537" d="M15 37L29 32L33 66L27 62L21 69Z"/>
</g>'''


def _river(goal, n):
    rng = random.Random(151 + n)
    sx = [548, 590, 525][n % 3]
    ink, sky, sun, lake = [
        ('#163e3a', '#faeacb', '#e66938', '#78b3a3'),
        ('#17384a', '#f9e6cf', '#cc4e38', '#8bb8c0'),
        ('#364536', '#fff1d2', '#df7634', '#90ac81')][n % 3]
    art = [_box(0, 0, 720, 480, sky)]
    art += [_dot(sx, 142, 86, sun)]
    for i in range(13):
        x = sx + rng.randint(-115, 18)
        art.append(_line(f'M{x} {158+i*5}h{rng.randint(35,165)}', sky, 1+i*.19))
    for i in range(3 + n % 3):
        x = 438 + (i % 2) * 28 + rng.randint(-5, 5)
        y = 47 + i * 14 + rng.randint(-3, 3)
        art.append(_line(f'M{x} {y}q7 -1 10 5q3 -7 12 -9', ink, 1.6))
    art += [
        _path('M0 205Q73 168 174 239L267 229Q344 229 405 195Q470 153 522 184Q563 204 635 141L720 122V300H0Z', '#deb782'),
        _path('M0 189C138 222 168 258 303 240S493 185 568 220Q650 177 720 154V305H0Z', '#9cae86'),
        _path('M0 242Q194 271 348 249T529 231Q647 194 720 146V288H0Z', lake),
        _box(0, 270, 720, 116, lake),
        _path('M0 217Q84 213 196 249T401 275Q126 276 0 321Z', '#467e6c'),
        _path('M720 167Q632 207 620 221T487 265L720 270Z', '#365f51')]
    for i in range(44):
        x = rng.randrange(531, 734)
        y = int(264 - .37*(x-531))
        art.append(_tree(x, y, rng.randint(12, 44), '#365f51'))
    for i in range(85):
        y = rng.randrange(276, 363)
        x = rng.randrange(75, 690)
        color = '#ffdb90' if abs(x - sx) < 58 else '#b8d2ac'
        art.append(_line(f'M{x} {y}h{rng.randint(4,51)}', color, rng.choice([1, 1.5, 2])))
    for i in range(29):
        x = sx + rng.randint(-56, 35)
        art.append(_line(f'M{x} {274+2*i}h{rng.randint(6,47)}', '#ffdea3', 2))
    art += [_path('M0 257Q99 279 142 323T379 356Q619 357 720 298V480H0Z', ink)]
    for edge in [0, 720]:
        for i in range(24):
            k = rng.randrange(0, 179)
            x = k if not edge else edge - k
            y = 347 + int(.18*k)
            art.append(_tree(x, y, rng.randint(28, max(36, 221-k)), ink))
    # Shore grasses, with fine ochre seedheads.
    for i in range(68):
        x = rng.choice([rng.randint(0, 274), rng.randint(550, 720)])
        y, lean = rng.randint(376, 494), rng.randint(-41, 31)
        h = rng.randint(17, 63)
        tint = rng.choice(['#699477', '#9ba571', '#c8ad65'])
        art.append(_line(f'M{x} 482Q{x-2} {y+1} {x+lean} {y+17-h}', tint, 1.2))
        art.append(_path(f'M{x+lean} {y+17-h}q-9 -7 -7 -13q8 4 7 13', tint))
    art.extend([_book(),
                _box(48, 36, 4, 17, sun),
                _txt('邀请函', 63, 50, 15, ink, weight=600),
                _txt('I N V I T A T I O N', 131, 49, 11, ink),
                _title(goal, 46, 62, 384, 119, 43, ink)])
    return ''.join(art)


def _poster(goal, n):
    paper, ink, hot = [
        ('#ffecc0', '#153dc1', '#fc4928'), ('#e6f2b8', '#152a76', '#ff5738'),
        ('#fbedda', '#4c247c', '#fb5428')][n % 3]
    art = [_box(0, 0, 720, 480, paper), _box(420, 0, 300, 480, ink),
           _box(39, 37, 90, 35, ink), _txt('邀请函', 84, 61, 18, paper, weight=700, center=True),
           _txt('INVITATION', 144, 61, 19, ink, weight=700),
           _line('M40 401H385', ink, 2),
           _title(goal, 38, 95, 348, 281, 74, ink, SANS, 900)]
    # Repeating optical marks and a large modular sun over a folded grid.
    for i in range(14):
        art.append(_path(f'M{40+i*9} 447l12 -26h5l-12 26Z', ink))
    art += [_dot(366, 433, 15, hot),
            _path('M420 0H720V300A300 300 0 0 1 420 0Z', hot),
            _dot(571, 149, 105, paper)]
    for j in range(12 + n % 4):
        art.append(_path('M571 25L589 149L571 273L553 149Z', ink,
                         f'transform="rotate({180*j/(12+n%4):g} 571 149)"'))
    art += [_dot(571, 149, 43, hot), _dot(571, 149, 21, paper)]
    for i in range(3):
        for j in range(2):
            x, y = 420 + 100*i, 280 + 100*j
            art.append(_box(x, y, 100, 100, hot if (i+j+n)%2 else paper))
            art.append(_path(f'M{x} {y}h100a100 100 0 0 1 -100 100Z', ink,
                             f'transform="rotate({90*((i+j+n)%4)} {x+50} {y+50})"'))
    return ''.join(art)


def _type(goal, n):
    ink, mark = '#292822', ['#b13929', '#984128', '#963435'][n % 3]
    art = [_box(0, 0, 720, 480, '#f8f5eb'),
           _txt('I N V I T A T I O N', 360, 64, 13, ink, SONG, 500, True),
           _line('M52 59H239M481 59H668', ink, .8),
           _title(goal, 360, 129, 608, 193, [58, 64, 52][n % 3], ink, SONG, 500, True),
           _box(327, 368, 66, 32, mark),
           _txt('邀请函', 360, 390, 16, '#fff7df', SONG, 600, True)]
    if n % 3 == 1:
        art += [_line('M335 104H385M335 333H385', mark, 1.5)]
    elif n % 3 == 2:
        art += [_line('M27 79V28H78M642 28H693V79M27 401V452H78M642 452H693V401', mark, 1)]
    for i in range(2):
        for j in range(8 + n % 5):
            x = [93, 627][i]
            art.append(_line(f'M{x} 414q-20 -16 0 -36q20 20 0 36Z', mark, .8)
                       .replace('<path ', f'<path transform="rotate({180*j/(8+n%5):g} {x} 396)" '))
    return ''.join(art)


def render(goal: str, key: str, round_no: int) -> str:
    """Render the supplied theme verbatim. The caller owns any example prompt."""
    if key not in ('A', 'B', 'C') or type(round_no) is not int or round_no < 0:
        raise ValueError('Invalid design or revision')
    if not isinstance(goal, str) or not goal.strip() or len(goal) > 100:
        raise ValueError('Expected 1–100 characters')
    body = {'A': _river, 'B': _poster, 'C': _type}[key](_clean(goal), round_no)
    return f'<svg xmlns="{NS}" width="720" height="480" viewBox="0 0 720 480">{body}</svg>'


_ALLOWED = {
    'svg': {'width', 'height', 'viewBox'},
    'rect': {'x', 'y', 'width', 'height', 'fill'},
    'circle': {'cx', 'cy', 'r', 'fill'},
    'text': {'x', 'y', 'font-size', 'font-weight', 'font-family', 'text-anchor',
             'fill', 'data-role', '{http://www.w3.org/XML/1998/namespace}space'},
    'g': {'transform'},
    'path': {'d', 'stroke', 'fill', 'transform', 'stroke-width'},
}


def _safe(node):
    tag = node.tag[len(NS)+2:]
    if node.tag != '{' + NS + '}' + tag or tag not in _ALLOWED:
        return False
    if set(node.attrib) - _ALLOWED[tag]:
        return False
    if tag == 'text' and (node.get('font-family') not in (SONG, SANS)
                           or node.get('data-role') not in ('goal', 'label')):
        return False
    for key, value in node.attrib.items():
        if key in ('stroke', 'fill') and not re.fullmatch(r'none|#[0-9a-fA-F]{6}', value):
            return False
        if any(c in value for c in '\\;:') or re.search(r'url\s*\(', value, re.I):
            return False
    return True


def verify(svg: str, goal: str) -> list[dict]:
    """Validate the serialized file. Measurements are conservative typographic estimates."""
    exact = fits = safe = False
    count = 0
    try:
        if len(svg) > 256000 or '<!' in svg or '<?' in svg:
            raise ValueError('Unsupported document')
        root = ET.fromstring(svg)
        texts = root.findall('{' + NS + '}text')
        safe = (root.tag == '{' + NS + '}svg' and all(map(_safe, root.iter()))
                and len(texts) == len(list(root.iter('{' + NS + '}text'))))
        title = [e for e in texts if e.get('data-role') == 'goal']
        count = len(title)
        exact = bool(count) and ''.join(e.text or '' for e in title) == _clean(goal)
        fits = (root.get('viewBox') == '0 0 720 480' and root.get('width') == '720'
                and root.get('height') == '480' and bool(count))
        bounds = []
        for e in texts:
            if e.get('text-anchor') not in ('start', 'middle'):
                fits = False
            x, y, size = [float(e.attrib[k]) for k in ('x', 'y', 'font-size')]
            width = size * _width(e.text or '')
            left = x - (width / 2 if e.get('text-anchor') == 'middle' else 0)
            right, top, bottom = left + width, y - size, y + .28*size
            if not (size >= 10 and 0 <= left <= right <= 720 and 0 <= top < bottom <= 480):
                fits = False
            if any(left < r and right > l and top < b and bottom > t for l,t,r,b in bounds):
                fits = False
            bounds.append((left, top, right, bottom))
    except (ET.ParseError, ValueError, TypeError, KeyError, OverflowError, AttributeError):
        fits = False
    return [
        dict(name='文案完整', passed=exact, detail=f'逐字核对标题，共 {count} 行' if exact else '标题缺失或与输入不符'),
        dict(name='排版边界', passed=fits, detail='按字号估算行框，无重叠或越界' if fits else '行框估算异常，请复查版面'),
        dict(name='安全独立文件', passed=safe, detail='仅含内联图形与文字' if safe else '文件结构或内容不符合安全规则')
    ]
