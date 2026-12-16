'use strict';

function environmentAt(tick) {
    return Object.values(session.environment).findLast(snapshot => snapshot.tick <= tick);
}

function showRoster(snapshot) {
    const sender = byId('sender');
    const previous = sender.value;
    sender.replaceChildren(new Option('Console', ''), ...snapshot.online.map(p => new Option(p.name, p.name)));
    if (snapshot.online.some(p => p.name === previous)) sender.value = previous;
    byId('worlds').replaceChildren(...Object.keys(snapshot.worlds).map(name => new Option(name, name)));
}

byId('environment').onclick = () => {
    if (!session) return;
    pause();
    const snapshot = environmentAt(tick);
    const player = snapshot.online.find(p => p.name === recipient.value);
    const dialog = byId('environmentDialog');
    dialog.querySelector('[role=alert]').textContent = '';
    byId('editTick').textContent = 'Tick ' + tick;
    byId('playerSettings').hidden = byId('playerSettings').disabled = byId('disconnect').hidden = !player;
    if (player) {
        byId('editingPlayer').textContent = player.name;
        for (const field of ['displayName', 'health', 'ping', 'world']) byId(field).value = player[field];
        byId('permissions').value = player.permissions.join(', ');
        byId('world').oninput = () => {
            const name = byId('world').value.trim();
            byId('worldTime').value = Object.hasOwn(snapshot.worlds, name)
                ? (snapshot.worlds[name] + tick - snapshot.tick) % 24000 : 0;
        };
        byId('world').oninput();
    }
    byId('online').textContent = 'Server · ' + snapshot.online.length + ' online';
    for (const field of ['capacity', 'tps', 'lagMillis']) byId(field).value = snapshot[field];
    byId('serverTime').valueAsNumber = snapshot.serverTime + tickTimes[tick] - tickTimes[snapshot.tick];
    dialog.showModal();
};

byId('conditions').onsubmit = event => {
    event.preventDefault();
    const changes = [{
        type: 'server', capacity: byId('capacity').valueAsNumber, tps: byId('tps').valueAsNumber,
        lagMillis: byId('lagMillis').valueAsNumber, serverTime: byId('serverTime').valueAsNumber
    }];
    if (recipient.value) changes.push({
        type: 'player', name: recipient.value, displayName: byId('displayName').value,
        health: byId('health').valueAsNumber, ping: byId('ping').valueAsNumber,
        permissions: byId('permissions').value.split(/[\s,]+/).filter(Boolean),
        world: byId('world').value.trim(), worldTime: byId('worldTime').valueAsNumber
    });
    submit('environment', { changes });
};

byId('disconnect').onclick = () =>
    submit('environment', { changes: [{ type: 'disconnect', name: recipient.value }] });
