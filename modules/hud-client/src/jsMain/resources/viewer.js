'use strict';

const { BrowserClient } = window['TitleManager.modules:hud-client'].dev.tarkan.titlemanager.hud;
const byId = id => document.getElementById(id);
const command = byId('command');
const packets = byId('packets');
const recipient = byId('recipient');
const version = byId('version');
const filename = byId('filename');
const text = byId('text');
let files;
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

function render(result, player) {
    session = result;
    version.replaceChildren(...result.versions.map(v => new Option('Minecraft ' + v, v)));
    version.value = result.version;
    recipient.replaceChildren(...result.players.map(name => new Option(name, name)));
    recipient.value = result.players.includes(player) ? player : result.players[0];
    byId('adapter').textContent = result.adapter;
    byId('count').textContent = result.packets.length;
    const clients = new Map(result.players.map(name => [name, new BrowserClient(result.version)]));
    packets.replaceChildren();
    let selected;
    for (const packet of result.packets) {
        let decoded;
        try {
            decoded = clients.get(packet.recipient).receive(packet.tick, packet.recipient, packet.id, packet.payload);
        } catch (error) {
            decoded = { type: 'Decode error', error: error.message };
        }
        const row = element('button', '');
        row.className = 'columns';
        row.append(element('code', packet.tick), element('span', packet.recipient),
            element('span', decoded.type), element('code', '0x' + packet.id.toString(16)));
        row.onclick = () => inspect(row, packet, decoded);
        packets.append(row);
        if (decoded.type === 'Title' && packet.recipient === recipient.value || decoded.error) selected = row;
    }
    const row = selected ?? packets.lastElementChild;
    byId('detail').hidden = !row;
    if (row) {
        row.click();
        packets.scrollTop = row.offsetTop - packets.clientHeight / 2;
    }
    const client = clients.get(recipient.value);
    client.advanceTo(result.tick);
    byId('title').textContent = client.title;
    byId('subtitle').textContent = client.subtitle;
}

async function submit(action, args = {}) {
    const status = byId('status');
    try {
        status.textContent = 'Running…';
        status.className = '';
        const response = await fetch('/session', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ action, ...args })
        });
        if (!response.ok) throw new Error('Cannot reach local simulation');
        const result = await response.json();
        if (result.error) throw new Error(result.error);
        if (action === 'files') {
            files = result.files;
            byId('directory').textContent = result.directory;
            filename.replaceChildren(...Object.keys(files).map(name => new Option(name, name)));
            filename.onchange();
            byId('editor').showModal();
            status.textContent = '';
            return;
        }
        render(result, action === 'join' ? args.name : recipient.value);
        document.querySelector('dialog[open]')?.close();
        byId('connection').textContent = 'Local simulation';
        byId('connection').className = 'push live';
        if (action === 'start') command.value = result.command;
        if (action === 'join' && command.value === result.command) {
            command.value = '/tm title msg ' + args.name + ' Hello';
        }
        status.textContent = result.warning ?? (action === 'reload' ?
            'Configuration reloaded. Commands ran again with the updated files.' :
            'Use <nl> between a title and subtitle.');
        if (result.warning) status.className = 'error';
    } catch (error) {
        if (error instanceof TypeError) {
            byId('connection').textContent = 'Disconnected';
            byId('connection').classList.remove('live');
        }
        if (session) version.value = session.version;
        const alert = document.querySelector('dialog[open] [role=alert]');
        const message = action === 'reload' ?
            'Reload failed. Keeping the last working configuration. ' + error.message : error.message;
        if (alert) alert.textContent = message;
        status.className = 'error';
        status.textContent = message;
    }
}

byId('configuration').onclick = () => submit('files');
byId('reload').onclick = () => submit('reload');
filename.onchange = () => {
    filename.disabled = false;
    text.value = files[filename.value];
    byId('editor').querySelector('[role=alert]').textContent = '';
};
text.oninput = () => { filename.disabled = text.value !== files[filename.value]; };
byId('save').onclick = () => submit('reload', {
    name: filename.value, original: files[filename.value], text: text.value
});
version.onchange = () => submit('version', { version: version.value });
recipient.onchange = () => render(session, recipient.value);
byId('join').onclick = () => {
    byId('joinPlayer').reset();
    byId('joinDialog').querySelector('[role=alert]').textContent = '';
    byId('joinDialog').showModal();
};
byId('joinPlayer').onsubmit = event => {
    event.preventDefault();
    submit('join', { name: byId('name').value });
};
for (const cancel of document.querySelectorAll('.cancel')) {
    cancel.onclick = () => cancel.closest('dialog').close();
}
byId('scale').onchange = event => byId('hud').style.setProperty('--scale', event.target.value);
byId('console').onsubmit = event => {
    event.preventDefault();
    submit('run', { command: command.value });
};
submit('start');
