'use strict';

const visualTags = new Set((
    'black dark_blue dark_green dark_aqua dark_red dark_purple gold gray dark_gray blue green aqua red ' +
    'light_purple yellow white grey dark_grey color colour c bold b italic i em underlined u ' +
    'strikethrough st obfuscated obf font shadow gradient rainbow reset style sprite head icon'
).split(' '));

function textFormat(yaml) {
    return yaml?.match(/^["']?textFormat["']?[ \t]*:[ \t]*["']?(legacy|minimessage|mixed)\b/m)?.[1];
}

// Frames inherit their caller's format. Show both syntaxes if two features share a file.
function animationFormat(files, path) {
    const fallback = textFormat(files['advanced.yml']) ?? 'legacy';
    const assets = new Map(Object.entries(files).map(([name, value]) => [name.toLowerCase(), value]));
    const references = new Map();
    const pending = [];
    function follow(value, mode) {
        for (const match of value.matchAll(/\$\{([\w-]+)(?=[:}])/g)) {
            const file = 'animations/' + match[1].toLowerCase() + '.txt';
            if (!assets.has(file)) continue;
            const modes = references.get(file) ?? new Set();
            if (modes.has(mode)) continue;
            modes.add(mode);
            references.set(file, modes);
            pending.push([assets.get(file), mode]);
        }
    }
    for (const [file, source] of assets) {
        if (!file.endsWith('.yml') || !source.includes('${')) continue;
        const mode = textFormat(source) ?? fallback;
        scanYaml(source, (value, kind) => {
            if (!kind) follow(value, mode);
        });
    }
    // Visit each (asset, format) once, even for cyclic or incomplete drafts.
    for (const [source, mode] of pending) follow(source, mode);
    const modes = references.get(path.toLowerCase());
    if (!modes) return fallback;
    return modes.size > 1 ? 'mixed' : modes.values().next().value;
}

// Divide YAML into authored values and structure without requiring a valid document on every keystroke.
function scanYaml(source, append) {
    let blockIndent = -1;
    source.split('\n').forEach((line, index) => {
        if (index) append('\n');
        const indent = line.search(/\S/);
        if (indent < 0 || (blockIndent >= 0 && indent > blockIndent)) return append(line);
        blockIndent = -1;
        const structure = /(?:^|(?<=[{,])|(?<=- ))[ \t]*(?:[\w.-]+|"[^"]*"|'[^']*')[ \t]*:(?=\s|$)|(?<!\S)#.*|"(?:\\.|[^"\\])*"?|'(?:''|[^'])*'?|(?<!\S)[|>][+-]?\d?(?=\s|$)/g;
        let offset = 0;
        for (const match of line.matchAll(structure)) {
            const token = match[0];
            append(line.slice(offset, match.index));
            if (token.startsWith('#')) append(token, 'comment');
            else if (token.endsWith(':')) append(token, 'key');
            else if (token.startsWith('"') || token.startsWith("'")) append(token);
            else {
                blockIndent = indent;
                append(token, 'key');
            }
            offset = match.index + token.length;
        }
        append(line.slice(offset));
    });
}

// Scan one frame at a time so an unfinished expression never consumes the next line.
function highlightFrame(line, append, mode) {
    const pattern = /\\.|%\{(?:builtin:)?[\w-]*|\$\{[\w-]*|\||[}:'">]|\[\d+(?:;\d+;\d+)?\]|[&§]x(?:[&§][\da-f]){6}|[&§][0-9a-fklmnor]|<\/?[!]?[\w#-]+(?=[:>\/]|$)/gi;
    const stack = [];
    let offset = 0;
    for (const match of line.matchAll(pattern)) {
        const token = match[0];
        const parent = stack.at(-1);
        const content = parent?.content;
        let kind;
        if (token.startsWith('%{') || token.startsWith('${')) {
            kind = token[0] === '%' ? 'placeholder' : 'animation';
            stack.push({ kind, gradient: /^%\{(?:builtin:)?gradient$/i.test(token) });
        } else if (token === '}' && parent && parent.kind !== 'tag') {
            kind = stack.pop().kind;
        } else if (parent?.kind === 'tag' && (token === '"' || token === "'")) {
            if (parent.quote && parent.quote !== token) continue;
            parent.quote = parent.quote ? null : token;
            continue;
        } else if (parent?.quote) {
            continue;
        } else if (token === '>' && parent?.kind === 'tag') {
            kind = stack.pop().kind;
        } else if (token === '|' && parent?.kind === 'placeholder' && !parent.gradient) {
            kind = parent.content = 'step';
        } else if (token === ':' && parent) {
            kind = parent.kind;
            parent.content = kind === 'animation' ? undefined : 'argument';
        } else if (token[0] === '[' && (!match.index || parent?.kind === 'animation')) {
            kind = 'timing';
        } else if (token[0] === '<' && mode !== 'legacy') {
            const name = token.replace(/^<\/?[!]?/, '').toLowerCase();
            if (!visualTags.has(name) && !/^#[\da-f]{6}$/.test(name)) continue;
            kind = 'tag';
            stack.push({ kind });
        } else if ((token[0] === '&' || token[0] === '§') && mode !== 'minimessage') {
            kind = 'legacy';
        } else continue;
        append(line.slice(offset, match.index), content);
        append(token, kind);
        offset = match.index + token.length;
    }
    append(line.slice(offset), stack.at(-1)?.content);
}

// The textarea owns the selection, clipboard, undo history and source. Only paint its mirror.
function showSource(files, path) {
    const mirror = byId('highlight');
    const mode = path.endsWith('.txt') ? animationFormat(files, path) : null;
    const fallback = textFormat(files['advanced.yml']) ?? 'legacy';
    let previous = [];
    function syncScroll() {
        mirror.scrollTop = text.scrollTop;
        mirror.scrollLeft = text.scrollLeft;
    }
    function repaint() {
        const output = document.createDocumentFragment();
        function append(value, kind) {
            if (!value) return;
            if (!kind) return output.append(value);
            const span = element('span', value);
            span.className = kind;
            output.append(span);
        }
        if (mode) {
            // Each frame is independent. Reuse unchanged lines when editing large files.
            const lines = text.value.split('\n');
            lines.forEach((line, index) => {
                if (line === previous[index]) return;
                if (index) append('\n');
                highlightFrame(line, append, mode);
                const row = mirror.children[index] ?? mirror.appendChild(document.createElement('span'));
                row.replaceChildren(output);
            });
            while (mirror.childElementCount > lines.length) mirror.lastChild.remove();
            previous = lines;
        } else {
            const format = textFormat(text.value) ?? fallback;
            scanYaml(text.value, (value, kind) => {
                if (kind) append(value, kind);
                else if (value) highlightFrame(value, append, format);
            });
            mirror.replaceChildren(output);
        }
        syncScroll();
    }
    mirror.replaceChildren();
    text.onscroll = syncScroll;
    repaint();
    return repaint;
}
