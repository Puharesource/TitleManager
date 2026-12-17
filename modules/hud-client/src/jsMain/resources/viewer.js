'use strict';

const { BrowserClock, BrowserClient } = window['TitleManager.modules:hud-client'].dev.tarkan.titlemanager.hud;
const byId = id => document.getElementById(id);
const command = byId('command');
const packets = byId('packets');
const recipient = byId('recipient');
const version = byId('version');
const filename = byId('filename');
const text = byId('text');
let files;
let repaintSource;
let session;

function element(tag, text) {
    const node = document.createElement(tag);
    node.textContent = text;
    return node;
}

function inspect(row, packet, decoded) {
    packets.querySelector('[aria-pressed=true]')?.setAttribute('aria-pressed', 'false');
    row.setAttribute('aria-pressed', 'true');
    const fields = byId('fields');
    fields.replaceChildren();
    for (const [name, value] of Object.entries(decoded)) {
        fields.append(element('dt', name), element('dd', JSON.stringify(value)));
    }
    const bytes = packet.id.toString(16).padStart(2, '0') + packet.payload;
    byId('size').textContent = bytes.length / 2 + ' B · ID + payload';
    byId('bytes').textContent = bytes.match(/../g).join(' ');
}

const adapter = byId('adapter');
const slider = byId('seek');
const play = byId('play');
let tick = 0;
let elapsed = 0;
let clock;
let tickTimes;
let stream;
let snapshot;
let client;
let animation;

function pause() {
    cancelAnimationFrame(animation);
    animation = null;
    play.textContent = 'Play';
}

function resume() {
    const start = performance.now() - elapsed;
    function frame(now) {
        seek(now - start);
        if (elapsed < tickTimes.at(-1)) animation = requestAnimationFrame(frame);
        else pause();
    }
    play.textContent = 'Pause';
    animation = requestAnimationFrame(frame);
}

function render(result, player, action) {
    version.replaceChildren(...result.versions.map(v => new Option('Minecraft ' + v, v)));
    version.value = result.version;
    adapter.replaceChildren(new Option('Automatic · ' + result.automatic, ''),
        ...result.adapters.map(name => new Option('Force · ' + name, name)));
    adapter.value = result.override ?? '';

    stream = [...result.packets, ...result.upcoming];
    clock = new BrowserClock(JSON.stringify(result.tickDurations));
    tickTimes = clock.tickTimes(result.endTick);
    slider.max = tickTimes.at(-1);
    // Seed seeking from the new timeline, even if the previous replay was longer.
    tick = result.tick;
    // Keep the partial client frame when regenerating the packet stream.
    let time = action === 'version' || action === 'adapter' ? elapsed : tickTimes[result.tick];
    // Open on the initial Hello after its 20-tick fade-in.
    if (action === 'start' && result.tick === 2) time = tickTimes[22];
    seek(time, player, true, result);
}

function seek(milliseconds, player = recipient.value, force = false, replay = session) {
    const previous = elapsed;
    elapsed = Math.max(0, Math.min(milliseconds, tickTimes.at(-1)));
    // Three 60 Hz frame steps must land on the 50 ms tick boundary.
    if (Math.abs(elapsed - Math.round(elapsed)) < 1e-8) elapsed = Math.round(elapsed);
    while (tick > 0 && tickTimes[tick] > elapsed) tick--;
    while (tickTimes[tick + 1] <= elapsed) tick++;
    slider.value = Math.round(elapsed);
    byId('position').textContent = 'Tick ' + tick + ' · ' + (elapsed / 1000).toFixed(3) + ' s';
    const current = environmentAt(tick, replay);
    const count = packets.childElementCount;
    // A client cannot rewind. Rebuild on backward seeks, roster changes and packet arrivals.
    const rebuild = force || elapsed < previous || snapshot !== current || stream[count]?.tick <= tick;
    if (rebuild) {
        snapshot = current;
        showRoster(current);
        const names = current.online.map(p => p.name);
        recipient.replaceChildren(...names.map(name => new Option(name, name)));
        recipient.value = names.includes(player) ? player : names[0] ?? '';
        client = inspectStream(replay.version);
        showPlayerList();
        resizeHud();
    }
    const title = client.title;
    const actionbar = client.actionbar;
    client.advanceToMillis(elapsed);
    // Fades need only an opacity change. Rebuild styled spans on arrivals or expiry.
    const changed = rebuild || title !== client.title || actionbar !== client.actionbar;
    if (changed) draw(client);
    byId('hud').style.opacity = client.opacity;
    byId('actionbar').style.opacity = client.actionbarOpacity;
    if (changed || Math.floor(previous / 50) !== Math.floor(elapsed / 50)) scrambleText();
}

function inspectStream(serverVersion) {
    const name = recipient.value;
    const target = new BrowserClient(serverVersion, clock, name, snapshot.disconnectedAt[name] ?? 0);
    packets.replaceChildren();
    let selected;
    for (const [index, packet] of stream.entries()) {
        if (packet.tick > tick) break;
        let decoded;
        try {
            decoded = target.receive(index, packet.tick, packet.recipient, packet.id, packet.payload);
        } catch (error) {
            decoded = { type: 'Decode error', error: error.message };
        }
        const row = element('button', '');
        row.className = 'columns';
        row.append(element('code', packet.tick), element('span', packet.recipient),
            element('span', decoded.type), element('code', '0x' + packet.id.toString(16)));
        row.onclick = () => inspect(row, packet, decoded);
        packets.append(row);
        if (['Title', 'Actionbar'].includes(decoded.type) && packet.recipient === recipient.value || decoded.error) selected = row;
    }
    byId('count').textContent = packets.childElementCount;
    const row = selected ?? packets.lastElementChild;
    byId('detail').hidden = !row;
    if (row) {
        row.click();
        packets.scrollTop = row.offsetTop - packets.clientHeight / 2;
    }
    return target;
}

function renderBossBars(guiHeight) {
    const {darkenSky, playMusic, fog} = client.bossBarEffects;
    const effects = byId('bossEffects');
    effects.textContent = [darkenSky && 'Dark sky', playMusic && 'Music', fog && 'Fog'].filter(Boolean).join(' · ');
    effects.hidden = !effects.textContent;
    byId('viewport').classList.toggle('dark-sky', darkenSky);
    byId('viewport').classList.toggle('fog', fog);
    const stack = byId('bossBars');
    stack.replaceChildren();
    // The client stops drawing at one third of the screen. The other
    // bars remain active, including their effects, when changing scale.
    for (const bar of client.bossBars) {
        if (12 + 19 * stack.childElementCount >= Math.floor(guiHeight / 3)) break;
        const row = element('div', '');
        row.append(formattedText(bar.text, bar.runs));
        const track = element('div', '');
        track.setAttribute('role', 'progressbar');
        track.setAttribute('aria-label', row.textContent);
        track.setAttribute('aria-valuenow', String(bar.progress * 100));
        track.dataset.color = bar.color;
        const fill = element('div', '');
        fill.style.width = bar.progress * 100 + '%';
        track.append(fill);
        for (let i = 1; i < bar.segments; i++) {
            const divider = element('span', '');
            divider.style.left = i * 100 / bar.segments + '%';
            track.append(divider);
        }
        row.append(track);
        stack.append(row);
    }
}

function draw(client) {
    renderSidebar(client.sidebar);
    byId('title').replaceChildren(formattedText(client.title ?? '', client.titleRuns));
    byId('subtitle').replaceChildren(formattedText(client.subtitle ?? '', client.subtitleRuns));
    byId('hotbar').hidden = !recipient.value;
    const actionbar = byId('actionbar');
    actionbar.replaceChildren(formattedText(client.actionbar ?? '', client.actionbarRuns));
    showPreviewWarnings();
}

function showPreviewWarnings() {
    showObjectWarning();
    const fonts = new Set();
    for (const span of byId('viewport').querySelectorAll('[data-preview-font]')) {
        fonts.add(span.dataset.previewFont);
    }
    const warning = byId('fontWarning');
    warning.hidden = fonts.size === 0;
    const message = fonts.size ? 'Preview uses a bundled fallback for ' + [...fonts].join(', ') +
        '. Glyphs may be missing and widths may differ. Check in game with your resource pack.' : '';
    if (warning.textContent !== message) warning.textContent = message;
}

async function viewerResponse(action, args) {
    if (action === 'import' || packageRequest) return packageResponse(action, args);
    if (sampleReplays) {
        const sample = sampleReplays[args.version ?? session?.version ?? '1.20.4'];
        if (action === 'replay') return { ...sample, tick: 0 };
        if (action === 'start' || action === 'version') return sample;
        throw new Error('This sample is read-only.');
    }
    const response = await fetch('/session', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ action, tick: action === 'start' ? undefined : tick, ...args })
    });
    if (!response.ok) throw new Error('Cannot reach local simulation');
    return response.json();
}

async function submit(action, args = {}) {
    if (action !== 'files') pause();
    const status = byId('status');
    document.querySelector('main').inert = true;
    byId('save').disabled = true;
    try {
        status.textContent = 'Running…';
        status.className = '';
        const result = await viewerResponse(action, args);
        if (result.error) throw new Error(result.error);
        if (action === 'files') {
            openEditor(result.files, result.directory);
            status.textContent = '';
            return;
        }
        const previousTime = elapsed;
        const previousPlayer = recipient.value;
        try {
            render(result, action === 'join' ? args.name : previousPlayer, action);
        } catch (error) {
            if (session) {
                elapsed = previousTime;
                render(session, previousPlayer, 'version');
            }
            throw error;
        }
        // Only a fully rendered replay may replace the editor inputs and download.
        session = result;
        if (action === 'import' || action === 'edit') showPackage(args, result);
        document.querySelector('dialog[open]')?.close();
        byId('connection').textContent = sampleReplays && !packageRequest ? 'Sample replay' : 'Local simulation';
        byId('connection').className = 'push live';
        if (action === 'start') command.value = result.command;
        if (action === 'join' && command.value === result.command) {
            command.value = '/tm title msg ' + args.name + ' Hello';
        }
        status.textContent = [result.warning, result.commandFeedback].filter(Boolean).join(' ') || (action === 'reload' ?
            'Configuration reloaded. Run a command to use the new files.' :
            sampleReplays ? '' : 'Use <nl> between a title and subtitle.');
        if (result.warning) status.className = 'error';
        if (action === 'replay' || action === 'run') resume();
    } catch (error) {
        if (error instanceof TypeError) {
            byId('connection').textContent = 'Disconnected';
            byId('connection').classList.remove('live');
        }
        if (session) {
            version.value = session.version;
            adapter.value = session.override ?? '';
        }
        const alert = document.querySelector('dialog[open] [role=alert]');
        let message = error.message;
        if (action === 'reload') message = 'Reload failed. Keeping the last working configuration. ' + message;
        if (action === 'edit') message = 'Keeping the last successful preview and download. ' + message;
        if (alert) alert.textContent = message;
        status.className = 'error';
        status.textContent = message;
    } finally {
        document.querySelector('main').inert = false;
        byId('save').disabled = false;
    }
}

function openEditor(contents, description) {
    files = contents;
    byId('directory').textContent = description;
    filename.replaceChildren(...Object.keys(files).map(name => new Option(name, name)));
    filename.onchange();
    byId('editor').showModal();
}

byId('configuration').onclick = () => submit('files');
byId('reload').onclick = () => submit('reload');
filename.onchange = () => {
    filename.disabled = false;
    text.value = files[filename.value];
    repaintSource = showSource(files, filename.value);
    byId('editor').querySelector('[role=alert]').textContent = '';
};

text.addEventListener('input', () => repaintSource());
text.oninput = () => { filename.disabled = text.value !== files[filename.value]; };
byId('save').onclick = () => submit('reload', {
    name: filename.value, original: files[filename.value], text: text.value
});
version.onchange = () => submit('version', { version: version.value });
adapter.onchange = () => submit('adapter', { adapter: adapter.value || null });
recipient.onchange = () => seek(elapsed, recipient.value, true);
slider.oninput = () => {
    pause();
    seek(slider.valueAsNumber);
};
play.onclick = () => {
    if (animation) pause();
    else if (elapsed === tickTimes.at(-1)) submit('replay', { tick: 0 });
    else resume();
};
byId('replay').onclick = () => submit('replay', { tick: 0 });
byId('tick').onclick = () => {
    pause();
    seek(tickTimes[tick + 1] ?? elapsed);
};
byId('frame').onclick = () => {
    pause();
    seek(elapsed + 1000 / 60);
};
byId('welcome').onclick = () => {
    if (!session) return;
    pause();
    byId('welcomeSeed').value = session.welcomeSeed;
    byId('welcomeVariant').value = session.welcomeVariant ?? '';
    byId('welcomeDialog').querySelector('[role=alert]').textContent = '';
    byId('welcomeDialog').showModal();
};
byId('welcomeForm').onsubmit = async event => {
    event.preventDefault();
    const settings = {
        welcomeSeed: byId('welcomeSeed').value.trim(),
        welcomeVariant: byId('welcomeVariant').value
    };
    const dialog = byId('welcomeDialog');
    dialog.inert = true;
    dialog.oncancel = event => event.preventDefault();
    dialog.querySelector('[role=alert]').textContent = 'Replaying Welcomes…';
    try {
        if (packageRequest) await submit('edit', { ...packageRequest, ...settings });
        else await submit('welcome', settings);
    } finally {
        dialog.inert = false;
        dialog.oncancel = null;
    }
};
byId('join').onclick = () => {
    pause();
    byId('joinPlayer').reset();
    byId('joinDialog').querySelector('[role=alert]').textContent = '';
    byId('joinDialog').showModal();
};
byId('joinPlayer').onsubmit = event => {
    event.preventDefault();
    const history = byId('history').value;
    submit('join', {
        name: byId('name').value, world: byId('joinWorld').value.trim(),
        returning: history === 'auto' ? null : history === 'later'
    });
};
for (const cancel of document.querySelectorAll('.cancel')) {
    cancel.onclick = () => cancel.closest('dialog').close();
}
function resizeHud() {
    const [width, height] = byId('resolution').value.split('×').map(Number);
    const scale = byId('scale');
    const max = client.guiScale(width, height, 4);
    for (const option of scale.options) option.disabled = Number(option.value) > max;
    scale.value = String(Math.min(Number(scale.value), max));
    const viewport = byId('viewport');
    renderBossBars(Math.ceil(height / Number(scale.value)));
    viewport.style.aspectRatio = width + ' / ' + height;
    viewport.style.setProperty('--gui-font', (800 * Number(scale.value) / width) + 'cqw');
}
byId('resolution').onchange = byId('scale').onchange = () => {
    resizeHud();
    showPreviewWarnings();
    scrambleText();
};
byId('console').onsubmit = event => {
    event.preventDefault();
    submit('run', { command: command.value, sender: byId('sender').value || null });
};
window.addEventListener('DOMContentLoaded', () => {
    if (sampleReplays) {
        document.body.classList.add('sample');
        byId('sampleInfo').hidden = false;
        for (const input of document.querySelectorAll('.settings:not(#importForm, #welcomeForm) :is(input, select)')) input.disabled = true;
        for (const close of document.querySelectorAll('.settings:not(#importForm, #welcomeForm) .cancel')) close.textContent = 'Close';
    }
    submit('start');
});
