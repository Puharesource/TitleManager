'use strict';

const visualTags = new Set((
    'black dark_blue dark_green dark_aqua dark_red dark_purple gold gray dark_gray blue green aqua red ' +
    'light_purple yellow white grey dark_grey color colour c bold b italic i em underlined u ' +
    'strikethrough st obfuscated obf font shadow gradient rainbow reset style sprite head icon'
).split(' '));

// Frames inherit their caller's format. Show both syntaxes if two features share a file.
function animationFormat(files, path, fallback) {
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
        if (file === 'icons.yml' || !file.endsWith('.yml') || !source.includes('${')) continue;
        for (const line of scanYaml(source, file, fallback).lines) {
            for (const part of line) if (!part.kind) follow(part.value, part.format);
        }
    }
    // Visit each (asset, format) once, even for cyclic or incomplete drafts.
    for (const [source, mode] of pending) follow(source, mode);
    const modes = references.get(path.toLowerCase());
    if (!modes) return fallback;
    return modes.size > 1 ? 'mixed' : modes.values().next().value;
}

// Divide YAML into authored values and structure without requiring a valid document on every keystroke.
function scanYaml(source, path, fallback = 'legacy') {
    const rootIndent = source.match(/^[ \t]*(?=[^\s#])/m)?.[0].length ?? 0;
    let format = fallback;
    let barFormat;
    let blockIndent = -1;
    let barIndent = -1;
    let mode;
    let quote;
    const lines = source.split('\n').map(line => {
        const parts = [];
        function append(value, kind, quote) {
            if (value) parts.push({value, kind, format: mode, quote});
        }
        const indent = line.search(/\S/);
        if (indent < 0 || (blockIndent >= 0 && indent > blockIndent)) {
            append(line);
            return parts;
        }
        let offset = 0;
        function quoted() {
            const start = offset;
            while (offset < line.length) {
                const char = line[offset++];
                if (char === quote) {
                    if (quote === "'" && line[offset] === "'") offset++;
                    else {
                        append(line.slice(start, offset), null, quote);
                        quote = null;
                        return;
                    }
                } else if (char === '\\' && quote === '"') offset++;
            }
            append(line.slice(start), null, quote);
        }
        // An indented continuation can contain '#' and YAML-looking keys.
        if (quote && indent > 0) {
            quoted();
            if (quote) return parts;
        }
        quote = null;
        blockIndent = -1;
        if (indent <= barIndent && line[indent] !== '#') barIndent = -1;
        mode = barIndent >= 0 ? 'bar' : undefined;
        const structure = /(?:^|(?<=[{,])|(?<=- ))[ \t]*(?:[\w.-]+|"[^"]*"|'[^']*')[ \t]*:(?=\s|$)|(?<!\S)#.*|(?<![^\s[,])["']|(?<!\S)[|>](?:[+-]?\d?|\d[+-])(?=\s|$)/g;
        while (offset < line.length) {
            structure.lastIndex = offset;
            const match = structure.exec(line);
            if (!match) break;
            const token = match[0];
            append(line.slice(offset, match.index));
            if (token.startsWith('#')) append(token, 'comment');
            else if (token.endsWith(':')) {
                const key = token.slice(0, -1).trim().replace(/^["']|["']$/g, '');
                const setting = key === 'textFormat' || (key === 'actionbarTextFormat' && path === 'welcome.yml');
                if (setting && indent === rootIndent) {
                    const value = line.slice(structure.lastIndex).match(/^\s*["']?(legacy|minimessage|mixed)\b/)?.[1];
                    if (key === 'textFormat') format = value ?? fallback;
                    else barFormat = value;
                }
                if (key === 'actionbar' && match.index === 0) barIndent = indent;
                if (path === 'icons.yml') mode = /^(atlas|sprite|head)$/.test(key) ? 'identifier' : 'plain';
                else if (key === 'actionbar') mode = 'bar';
                else if (key !== 'text') mode = undefined;
                append(token, 'key');
            } else if (token === '"' || token === "'") {
                quote = token;
                append(token);
                offset = match.index + 1;
                quoted();
                continue;
            } else {
                blockIndent = indent;
                append(token, 'key');
            }
            offset = match.index + token.length;
        }
        append(line.slice(offset));
        return parts;
    });
    // The setting can follow the text it governs, including in an inline mapping.
    for (const line of lines) {
        for (const part of line) {
            if (part.format === 'bar') part.format = barFormat ?? format;
            else part.format ??= format;
        }
    }
    return {format, lines};
}

// Scan one frame at a time so an unfinished expression never consumes the next line.
function highlightFrame(line, append, mode, quote) {
    // Match escaped delimiters as the plugin sees them, but paint the original YAML spelling.
    if (quote && line.includes(quote === '"' ? '\\' : "''")) {
        const raw = line;
        const offsets = [];
        line = '';
        for (let i = 0; i < raw.length; i++) {
            offsets.push(i);
            if (quote === '"' ? raw[i] === '\\' && /["\\]/.test(raw[i + 1]) : raw.startsWith("''", i)) i++;
            line += raw[i];
        }
        offsets.push(raw.length);
        const paint = append;
        let cursor = 0;
        append = (value, kind) => {
            const start = offsets[cursor];
            cursor += value.length;
            paint(raw.slice(start, offsets[cursor]), kind);
        };
    }
    const pattern = /\\.|%\{(?:builtin:)?[\w-]*|\$\{[\w-]*|\||[}:'">]|\[\d+(?:;\d+;\d+)?\]|[&§]x(?:[&§][\da-f]){6}|[&§][0-9a-fklmnor]|<\/?[!]?[\w#-]+(?=[:>\/]|$)/gi;
    const data = mode === 'identifier' || mode === 'plain';
    const literal = mode === 'identifier' ? 'argument' : undefined;
    const stack = [];
    let offset = 0;
    for (const match of line.matchAll(pattern)) {
        const token = match[0];
        const parent = stack.at(-1);
        const content = parent ? parent.content : literal;
        let kind;
        if (token.startsWith('%{') || (!data && token.startsWith('${'))) {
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
        } else if (data) {
            continue;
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
    append(line.slice(offset), stack.length ? stack.at(-1).content : literal);
}

// The textarea owns the selection, clipboard, undo history and source. Only paint its mirror.
function showSource(files, path) {
    const mirror = byId('highlight');
    const fallback = path === 'advanced.yml' ? 'legacy' : scanYaml(files['advanced.yml'] ?? '', 'advanced.yml').format;
    const mode = path.endsWith('.txt') ? animationFormat(files, path, fallback) : null;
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
        // A YAML line can change meaning when a format, quote or block above it changes.
        // Compare its authored segments before repainting the highlighted row.
        const lines = mode ? text.value.split('\n').map(value => [{value, format: mode}])
            : scanYaml(text.value, path, fallback).lines;
        lines.forEach((segments, index) => {
            const old = previous[index];
            if (old?.length === segments.length && segments.every(({value, kind, format, quote}, i) =>
                value === old[i].value && kind === old[i].kind && format === old[i].format && quote === old[i].quote
            )) return;
            if (index) append('\n');
            for (const {value, kind, format, quote} of segments) {
                if (kind) append(value, kind);
                else highlightFrame(value, append, format, quote);
            }
            const row = mirror.children[index] ?? mirror.appendChild(document.createElement('span'));
            row.replaceChildren(output);
        });
        while (mirror.childElementCount > lines.length) mirror.lastChild.remove();
        previous = lines;
        syncScroll();
    }
    mirror.replaceChildren();
    text.onscroll = syncScroll;
    repaint();
    return repaint;
}
