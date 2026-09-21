"""Extrait les littéraux de chaînes traduisibles d'un fichier Kotlin vers S.t()/S.f(),
et alimente un JSON clé → texte français. Usage: i18n.py <file.kt> [--dry]"""
import re, sys, json, os, unicodedata

STORE = os.path.expanduser(os.environ.get('CLAUDE_JOB_DIR','') + '/tmp/i18n_fr.json')
strings = json.load(open(STORE)) if os.path.exists(STORE) else {}
text_to_key = {v: k for k, v in strings.items()}

SEED = set(json.load(open(os.path.expanduser(os.environ.get('CLAUDE_JOB_DIR','') + '/tmp/exercise_names.json'))))

SKIP_PREFIX = re.compile(r'^(SELECT|INSERT|UPDATE|DELETE|CREATE|ALTER|PRAGMA|WHERE|FROM|GROUP|ORDER|https?:|CASE|BEGIN|COMMIT|ROLLBACK|com\.|android|fonte\.db)', re.I)
SKIP_EXACT = {"kg", "g", "cl", "ml", "min", "s", "h", "%", "reps", "rep", "kcal", "MET", "RIR", "1RM", "—", "·", " ", "", "+", "-", "−", "×", "/", ":", ", ", " · ", " — ", "…", "?", "!", ".", "\\n", "\\u00A0", "\\u202F",
              "dd/MM/yyyy", "dd/MM", "d MMMM", "d MMMM yyyy", "EEEE d MMMM", "LLLL yyyy", "d MMM", "d/M", "ddMMyyyy", "yyyy-MM-dd", "tnum", "JJ/MM/AAAA",
              "UTF-8", "text/plain", "application/json", "GET", "User-Agent", "Accept", "fr", "en"}
CALL_SKIP = re.compile(r'(key\s*=\s*$)|(\.(startsWith|endsWith|contains|equals|substringBefore|substringAfter|removePrefix|removeSuffix|replace|split|lowercase|uppercase|trim|padStart|joinToString|format|matches|indexOf|Regex|encodeURLParameter)\(\s*$)|(Regex\(\s*$)|(==\s*$)|(!=\s*$)|(\bto\s*$)|(arrayOf\(\s*$)|(put\(\s*$)|(header\(\s*$)|(const val [A-Z_]+\s*=\s*$)|(\.name\s*==\s*$)|(getOrElse\(\s*$)|(\bof\(\s*$)', re.S)

def ascii_key(text):
    t = unicodedata.normalize('NFKD', text).encode('ascii','ignore').decode()
    t = re.sub(r'\{\d+\}', ' ', t)
    words = re.findall(r'[a-zA-Z0-9]+', t.lower())
    return '_'.join(words[:6]) or 'txt'

def unique_key(text, base):
    if text in text_to_key: return text_to_key[text]
    k = base; i = 2
    while k in strings: k = f"{base}_{i}"; i += 1
    strings[k] = text; text_to_key[text] = k
    return k

def parse_literal(src, i):
    """src[i] == '"' (not raw). Returns (end_index_exclusive, parts) where parts = list of ('s', text) | ('e', expr)."""
    assert src[i] == '"'
    j = i + 1; parts = []; buf = ''
    while j < len(src):
        c = src[j]
        if c == '\\':
            buf += src[j:j+2]; j += 2; continue
        if c == '"':
            if buf: parts.append(('s', buf))
            return j + 1, parts
        if c == '$':
            if j+1 < len(src) and src[j+1] == '{':
                depth = 1; k = j + 2
                while k < len(src) and depth:
                    if src[k] == '{': depth += 1
                    elif src[k] == '}': depth -= 1
                    elif src[k] == '"':
                        k2, _ = parse_literal(src, k); k = k2; continue
                    k += 1
                if buf: parts.append(('s', buf)); buf = ''
                parts.append(('e', src[j+2:k-1])); j = k; continue
            m = re.match(r'\$([A-Za-z_][A-Za-z0-9_]*)', src[j:])
            if m:
                if buf: parts.append(('s', buf)); buf = ''
                parts.append(('e', m.group(1))); j += m.end(); continue
        buf += c; j += 1
    raise ValueError('unterminated')

def translatable(text):
    if text in SKIP_EXACT: return False
    if SKIP_PREFIX.match(text.strip()): return False
    if not re.search(r'[A-Za-zÀ-ÿ]{2,}', text): return False
    if re.fullmatch(r'[A-Z0-9_]+', text) and ('_' in text or len(text) <= 3): return False
    if text.strip() in SEED: return False
    if re.fullmatch(r'[a-z][a-z0-9-]*', text): return False
    if re.fullmatch(r'\{\d+\}( ?(kg|g|cl|ml|%|min|s|h|reps?))?', text.strip()): return False
    return True

def process(path, dry=False):
    src = open(path, encoding='utf-8').read()
    out = []; i = 0; changed = 0; skipped = []
    while i < len(src):
        # skip comments
        if src.startswith('//', i):
            k = src.find('\n', i); k = len(src) if k < 0 else k
            out.append(src[i:k]); i = k; continue
        if src.startswith('/*', i):
            k = src.find('*/', i) + 2
            out.append(src[i:k]); i = k; continue
        if src.startswith('"""', i):
            k = src.find('"""', i + 3) + 3
            out.append(src[i:k]); i = k; continue
        if src[i] == "'":
            m = re.match(r"'(\\.|[^'\\])'", src[i:])
            if m: out.append(m.group(0)); i += m.end(); continue
        if src[i] == '"':
            end, parts = parse_literal(src, i)
            before = ''.join(out)[-80:]
            text = ''; args = []
            for kind, val in parts:
                if kind == 's': text += val
                else:
                    text += '{%d}' % len(args); args.append(val)
            lit = src[i:end]
            if translatable(text) and not CALL_SKIP.search(before) and '{' not in ''.join(v for k,v in parts if k=='s'):
                key = unique_key(text, ascii_key(text))
                if args: rep = 'S.f("%s", %s)' % (key, ', '.join(args))
                else: rep = 'S.t("%s")' % key
                out.append(rep); changed += 1
            else:
                out.append(lit); skipped.append(text)
            i = end; continue
        out.append(src[i]); i += 1
    new = ''.join(out)
    if changed and 'import com.fonte.i18n.S\n' not in new:
        new = re.sub(r'^(package [^\n]+\n)', r'\1\nimport com.fonte.i18n.S\n', new, count=1, flags=re.M)
    if not dry:
        open(path, 'w', encoding='utf-8').write(new)
        json.dump(strings, open(STORE, 'w'), ensure_ascii=False, indent=1)
    return changed, skipped

if __name__ == '__main__':
    dry = '--dry' in sys.argv
    for path in [a for a in sys.argv[1:] if not a.startswith('--')]:
        changed, skipped = process(path, dry)
        print(f"{path}: {changed} extraites, {len(skipped)} laissées")
        if '--show' in sys.argv:
            for s in skipped: print('   -', s[:70])
