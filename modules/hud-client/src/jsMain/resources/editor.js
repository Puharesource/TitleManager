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
    const mappings = [];
    let mode;
    let quote;
    const lines = source.split('\n').map(line => {
        const parts = [];
        function append(value, kind, quote) {
            if (value) parts.push({value, kind, format: mode, quote});
        }
        const indent = line.search(/\S/);
        parts.continued = indent < 0 || (blockIndent >= 0 && indent > blockIndent) || (quote && indent > 0);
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
        if (path !== 'gradients.yml' || mode !== 'stop') mode = barIndent >= 0 ? 'bar' : undefined;
        const structure = /(?:^|(?<=[{,])|(?<=- ))[ \t]*(?:[\w.-]+|"[^"]*"|'[^']*')[ \t]*:(?=\s|$)|(?<!\S)#.*|(?<![^\s[,])["']|(?<!\S)[|>](?:[+-]?\d?|\d[+-])(?=\s|$)/g;
        // A sibling key (for example duration) can change the current mode.
        // Keep the enclosing mapping's mode until its closing brace.
        function plain(value) {
            for (const char of value) {
                if (char === '{') mappings.push(mode);
                if (char === '}') mappings.pop();
            }
            append(value);
        }
        while (offset < line.length) {
            structure.lastIndex = offset;
            const match = structure.exec(line);
            if (!match) break;
            const token = match[0];
            plain(line.slice(offset, match.index));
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
                else if (path === 'gradients.yml') mode = key === 'colors' ? 'stop' : 'plain';
                else if (path === 'styles.yml') mode = key === 'color' ? 'color' : 'plain';
                else if (key === 'actionbar') mode = 'bar';
                else if (key === 'text') mode = mappings.length ? mappings.at(-1) : barIndent >= 0 ? 'bar' : undefined;
                else mode = undefined;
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
        plain(line.slice(offset));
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

function editorColors() {
    return window['TitleManager.modules:hud-client'].dev.tarkan.titlemanager.hud;
}

function sourceColor(value) {
    if (/^oklch\(/i.test(value)) return editorColors().previewColor(value);
    if (/^#[\da-f]{6}$/i.test(value)) return value;
    const name = value.toLowerCase().replace(/^(dark_)?grey$/, '$1gray');
    return Object.hasOwn(palette, name) ? palette[name] : null;
}

// Keep each OKLCH argument intact, including whitespace within the parentheses.
function inlineGradient(tail, legacy) {
    const match = legacy ? /^:\[([^\]{}]+)](?=[^}])/.exec(tail) : /^:([^<>]+)(?=>)/.exec(tail);
    if (!match) return;
    const stops = [], authored = [];
    let mode;
    const parts = match[1].split(legacy ? /(\s*,\s*)/ : /(:)/);
    for (let i = 0; i < parts.length; i += 2) {
        const value = parts[i];
        if (legacy && /^(bold|strikethrough|underline|magic)$/i.test(value)) continue;
        if (legacy && /^oklch( long)?$/i.test(value)) {
            if (mode && mode !== value.toLowerCase()) return;
            mode = value.toLowerCase();
            continue;
        }
        if (legacy ? !/^(?:#|oklch\()/i.test(value) : /^oklch\(/i.test(value)) return;
        const color = sourceColor(value);
        if (!color) return;
        authored.push(value);
        stops.push(color);
    }
    if (stops.length < 2) return;
    const samples = mode && editorColors().previewGradient(authored, mode, 64);
    return {parts, stops, samples, length: match[0].length};
}

// Reuse the YAML editor's quoted values and comment boundaries. Resolve again on file
// switches so references see unsaved changes in other files in the package.
function namedGradients(source) {
    const gradients = new Map();
    const fields = [];
    for (const line of scanYaml(source, 'gradients.yml').lines) {
        for (const {kind, value} of line) {
            if (kind === 'key') fields.push({key: value.slice(0, -1).trim().replace(/^["']|["']$/g, ''), raw: ''});
            else if (!kind && fields.length) fields.at(-1).raw += value;
        }
        if (fields.length) fields.at(-1).raw += '\n';
    }
    if (fields[0]?.key !== 'gradients') return gradients;
    const {previewGradient} = editorColors();
    for (let i = 1; i < fields.length; i++) {
        const name = fields[i].key.toLowerCase();
        const definition = {};
        while (['colorSpace', 'precision', 'colors'].includes(fields[i + 1]?.key)) {
            const {key, raw} = fields[++i];
            definition[key] = raw.trim().replace(/[\s,}]+$/, '').replace(/^(['"])(.*)\1$/, '$2');
        }
        const {colorSpace, colors, precision} = definition;
        if (!/^(?:hsl|oklch)( long)?$/i.test(colorSpace) || !/^\d+$/.test(precision) || precision < 1 || precision > 2147483647) continue;
        const values = colors?.startsWith('[') && colors.endsWith(']')
            ? colors.slice(1, -1).split(',') : colors?.split(/^\s*-\s+/m).slice(1);
        if (!values || values.length < 2) continue;
        const authored = values.map(value => value.trim().replace(/^(['"])(.*)\1$/, '$2'));
        const stops = authored.map(value => /^(?:#|oklch\()/i.test(value) && sourceColor(value));
        if (stops.some(stop => !stop)) continue;
        const samples = previewGradient(authored, colorSpace, Number(precision));
        gradients.set(name, {stops, samples});
    }
    return gradients;
}

// Scan one frame at a time so an unfinished expression never consumes the next line.
function highlightFrame(line, append, mode, quote, gradients) {
    if (mode === 'color' || mode === 'stop') {
        const match = /^\s*(#[\da-f]{6}|oklch\([^()]*\)|\w+)(?=["']?[\s,}]*$)/i.exec(line);
        const color = match && sourceColor(match[1]);
        if (!color || (quote && !line.endsWith(quote)) || (mode === 'stop' ? !/^(?:#|oklch\()/i.test(match[1]) : /^oklch\(/i.test(match[1]))) {
            return append(line);
        }
        const start = match[0].length - match[1].length;
        append(line.slice(0, start));
        append(match[1], 'argument', color);
        return append(line.slice(match[0].length));
    }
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
        append = (value, kind, preview) => {
            const start = offsets[cursor];
            cursor += value.length;
            paint(raw.slice(start, offsets[cursor]), kind, preview);
        };
    }
    const pattern = /\\.|%\{(?:builtin:)?[\w-]*|\$\{[\w-]*|\||[}:'">]|\[\d+(?:;\d+;\d+)?\]|[&§]x(?:[&§][\da-f]){0,6}|[&§][0-9a-fklmnor]|<\/?[!]?[\w#-]+(?=[:>\/]|$)/gi;
    const data = mode === 'identifier' || mode === 'plain';
    const literal = mode === 'identifier' ? 'argument' : undefined;
    const stack = [];
    const lastBrace = line.lastIndexOf('}');
    let offset = 0;
    let match;
    while ((match = pattern.exec(line))) {
        const token = match[0];
        const parent = stack.at(-1);
        const content = parent ? parent.content : literal;
        let kind, preview;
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
            const opening = !token.startsWith('</') && !token.startsWith('<!');
            stack.push({ kind, name: opening ? name : null });
            if (opening && line[match.index + token.length] === '>') preview = sourceColor(name);
        } else if ((token[0] === '&' || token[0] === '§') && mode !== 'minimessage') {
            kind = 'legacy';
            if (!stack.some(entry => entry.kind === 'tag')) {
                preview = token.length === 14 ? '#' + token.slice(2).replace(/[&§]/g, '')
                    : legacyColors[parseInt(token[1], 16)];
            }
        } else continue;
        const value = line.slice(offset, match.index);
        const colorArg = token === '>' && ['color', 'colour', 'c'].includes(parent?.name);
        append(value, content, colorArg && sourceColor(value));
        if (lastBrace > match.index && kind === 'animation' && /^\$\{(?:c?gradient|cycle)$/i.test(token)) {
            const cycle = token.slice(2).toLowerCase() === 'cycle';
            const reference = (cycle ? /^:(\[\d+(?:;\d+;\d+)?])?([^{}]+)(?=})/
                : /^:(\[\d+(?:;\d+;\d+)?])?\[([^\];{}]+)(?=(?:;[^\]]+)?][^}])/).exec(line.slice(pattern.lastIndex));
            if (reference) {
                const [, timing, name] = reference;
                append(token + ':', kind);
                if (timing) append(timing, 'timing');
                if (!cycle) append('[');
                append(name, 'argument', gradients.get(name.toLowerCase()) ?? {unresolved: name});
                offset = pattern.lastIndex += reference[0].length;
                continue;
            }
        }
        const current = stack.at(-1);
        const legacyGradient = lastBrace > match.index && current?.gradient && token.startsWith('%{');
        const gradient = !data && (legacyGradient || (token[0] === '<' && current?.name === 'gradient'))
            && inlineGradient(line.slice(pattern.lastIndex), legacyGradient);
        if (gradient) {
            const prefix = token.length - 'gradient'.length;
            append(token.slice(0, prefix), kind);
            append(token.slice(prefix), kind, gradient);
            append(':', kind);
            if (legacyGradient) append('[', 'argument');
            for (const part of gradient.parts) append(part, part === ':' ? kind : 'argument', sourceColor(part));
            if (legacyGradient) append(']', 'argument');
            current.content = 'argument';
            offset = pattern.lastIndex += gradient.length;
            continue;
        }
        if (preview && kind === 'tag') {
            append('<', kind);
            append(token.slice(1), kind, preview);
        } else append(token, kind, preview);
        offset = match.index + token.length;
    }
    append(line.slice(offset), stack.length ? stack.at(-1).content : literal);
}

function hexLabel(value) {
    return (value.length === 4 ? value.replace(/[\da-f]/gi, '$&$&') : value).toUpperCase();
}

function colourReplacement(value, select, hex) {
    if (/^oklch\(/i.test(value)) return editorColors().oklchReplacement(hex);
    if (value.startsWith('#')) return /[a-f]/.test(value) ? hex.toLowerCase() : hex.toUpperCase();
    if (/^[&§]/.test(value)) {
        if (value.length === 2) {
            const code = select.selectedIndex.toString(16);
            return value[0] + (/[A-F]/.test(value) ? code.toUpperCase() : code);
        }
        const digits = /[A-F]/.test(value) ? hex.toUpperCase() : hex.toLowerCase();
        return value.replace(/[\da-f]/gi, (_, index) => digits[(index - 1) / 2]);
    }
    return value.toUpperCase() === value ? select.value.toUpperCase() : select.value;
}

// Shorthand colours are tag names. Find the matching closer only when editing,
// staying within this YAML scalar or animation frame, including nested colours.
function closingColour(lines, row, range, gradients) {
    let offset = 0, depth = 0, closing;
    function visit(value, kind, preview) {
        if (offset >= range.start && kind === 'tag' && closing === undefined) {
            const tag = value.toLowerCase();
            if (preview && tag === range.tag) depth++;
            if (tag === '</' + range.tag && --depth === 0) closing = offset + 2;
            if (tag === '<reset') closing = null;
        }
        offset += value.length;
    }
    for (const segment of lines[row]) {
        if (offset + segment.value.length > range.start) {
            highlightFrame(segment.value, visit, segment.format, segment.quote, gradients);
            break;
        }
        offset += segment.value.length;
    }
    while (closing === undefined && lines[++row]?.continued) {
        offset++;
        const segment = lines[row][0];
        if (segment) highlightFrame(segment.value, visit, segment.format, segment.quote, gradients);
    }
    return closing;
}

function pickColour(lineStart, range, closing) {
    const {colour} = range;
    const start = lineStart + range.start;
    const end = lineStart + range.end;
    const dialog = byId('colourPicker');
    const select = byId('minecraftColour');
    const hex = byId('hexColour');
    const rgb = byId('rgbColour');
    const limited = colour.length === 4;
    hex.parentElement.hidden = hex.disabled = rgb.disabled = limited;
    select.parentElement.hidden = !limited;
    const names = Object.keys(palette);
    select.replaceChildren(...names.map(name => new Option(name + ' · ' + hexLabel(palette[name]), name)));
    select.selectedIndex = legacyColors.indexOf(colour);
    hex.value = rgb.value = hexLabel(colour);
    select.oninput = () => rgb.value = hexLabel(palette[select.value]);
    rgb.oninput = () => hex.value = rgb.value.toUpperCase();
    hex.oninput = () => { if (hex.validity.valid) rgb.value = hex.value; };
    const value = text.value.slice(start, end);
    // Drop the temporary field's undo steps before hiding it. Chromium shares
    // one history across all text controls, even those in a closed dialog.
    function closePicker() {
        hex.replaceWith(hex.cloneNode());
        dialog.close();
        text.focus();
    }
    dialog.oncancel = closePicker;
    dialog.querySelector('.cancel').onclick = closePicker;
    dialog.querySelector('form').onsubmit = event => {
        event.preventDefault();
        const replacement = colourReplacement(value, select, hex.value);
        closePicker();
        if (rgb.value.toUpperCase() === hexLabel(colour)) return;
        const tail = closing ? text.value.slice(end, lineStart + closing) + replacement : '';
        text.setSelectionRange(start, closing ? lineStart + closing + value.length : end);
        // A single native insertion keeps the textarea's undo history and dispatches input.
        document.execCommand('insertText', false, replacement + tail);
        text.setSelectionRange(start, start + replacement.length);
    };
    dialog.showModal();
    (limited ? select : hex).focus();
}

// The textarea owns the selection, clipboard, undo history and source. Only paint its mirror.
function showSource(files, path) {
    const mirror = byId('highlight');
    const fallback = path === 'advanced.yml' ? 'legacy' : scanYaml(files['advanced.yml'] ?? '', 'advanced.yml').format;
    const mode = path.endsWith('.txt') ? animationFormat(files, path, fallback) : null;
    const gradients = namedGradients(files['gradients.yml'] ?? '');
    let previous = [];
    const readout = byId('colourPreview');
    const edit = byId('editColour');
    const ranges = [];
    function showColour() {
        const position = text.selectionStart;
        const lines = text.value.slice(0, position).split('\n');
        const column = lines.at(-1).length;
        const range = ranges[lines.length - 1]?.find(({start, end}) => column >= start && column <= end);
        readout.value = range?.label ?? '';
        const lineStart = position - column;
        edit.disabled = !range?.colour || text.selectionEnd > lineStart + range.end;
        edit.onclick = () => pickColour(lineStart, range,
            range.tag && closingColour(previous, lines.length - 1, range, gradients));
    }
    // Clicking inside a range restored by Undo can collapse it after the click
    // handler runs. A collapsed caret fires selectionchange without a new select.
    text.onselectionchange = text.onkeyup = text.onclick = text.onselect = showColour;
    function syncScroll() {
        mirror.scrollTop = text.scrollTop;
        mirror.scrollLeft = text.scrollLeft;
    }
    function repaint() {
        const output = document.createDocumentFragment();
        let column = 0, rowRanges;
        function append(value, kind, preview) {
            if (!value) return;
            column += value.length;
            if (!kind) return output.append(value);
            const span = element('span', value);
            span.className = kind;
            if (preview?.unresolved) {
                span.style.textDecoration = 'wavy underline #ffabb2';
                rowRanges.push({start: column - value.length, end: column, label: 'Unresolved gradient · ' + preview.unresolved});
            } else if (preview) {
                const stops = preview.stops ?? [preview];
                span.style.borderBottom = '4px solid ' + stops[0];
                if (stops.length > 1) {
                    const colors = (preview.samples ?? stops).join(', ');
                    span.style.borderImage = 'linear-gradient(to right, ' + colors + ') 1';
                }
                const range = {start: column - value.length, end: column, label: stops.map(hexLabel).join(' → '),
                    colour: typeof preview === 'string' ? preview : null};
                rowRanges.push(range);
                if (kind === 'tag' && range.colour) range.tag = value.toLowerCase();
            }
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
            column = 0;
            ranges[index] = rowRanges = [];
            for (const {value, kind, format, quote} of segments) {
                if (kind) append(value, kind);
                else highlightFrame(value, append, format, quote, gradients);
            }
            const row = mirror.children[index] ?? mirror.appendChild(document.createElement('span'));
            row.replaceChildren(output);
        });
        while (mirror.childElementCount > lines.length) mirror.lastChild.remove();
        previous = lines;
        ranges.length = lines.length;
        showColour();
        syncScroll();
    }
    mirror.replaceChildren();
    text.onscroll = syncScroll;
    repaint();
    return repaint;
}
