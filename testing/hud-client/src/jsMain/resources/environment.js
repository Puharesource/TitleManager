'use strict';

function environmentAt(tick, replay = session) {
    return Object.values(replay.environment).findLast(snapshot => snapshot.tick <= tick);
}

function showRoster(snapshot) {
    const sender = byId('sender');
    const previous = sender.value;
    sender.replaceChildren(new Option('Console', ''), ...snapshot.online.map(p => new Option(p.name, p.name)));
    if (snapshot.online.some(p => p.name === previous)) sender.value = previous;
    byId('worlds').replaceChildren(...Object.keys(snapshot.worlds).map(name => new Option(name, name)));
}

const playerFields = byId('playerSettings').querySelectorAll('input:not(#permissions, #worldTime), select');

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
        for (const field of playerFields) {
            if (field.type === 'checkbox') field.checked = player[field.id];
            else field.value = player[field.id];
        }
        byId('maxHealth').oninput = () => { byId('health').max = byId('maxHealth').value; };
        byId('maxHealth').oninput();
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
    const player = recipient.value && {
        name: recipient.value, worldTime: byId('worldTime').valueAsNumber,
        permissions: byId('permissions').value.split(/[\s,]+/).filter(Boolean)
    };
    if (player) {
        const previous = environmentAt(tick).online.find(p => p.name === player.name);
        for (const field of playerFields) {
            const value = field.type === 'checkbox' ? field.checked :
                field.type === 'number' ? field.valueAsNumber : field.value;
            // Let destinations choose their biome and dimension, and new connections drop old overlays.
            if (['biome', 'dimension', 'actionbarSuspended', 'pluginBossBar'].includes(field.id) && value === previous[field.id]) continue;
            player[field.id] = value;
        }
        player.world = player.world.trim();
    }
    if (packageRequest) return applyScenarioEdit(byId('environmentDialog'), { player });
    const changes = [{
        type: 'server', capacity: byId('capacity').valueAsNumber, tps: byId('tps').valueAsNumber,
        lagMillis: byId('lagMillis').valueAsNumber, serverTime: byId('serverTime').valueAsNumber
    }];
    if (player) changes.push({ type: 'player', ...player });
    submit('environment', { changes });
};

byId('disconnect').onclick = () =>
    submit('environment', { changes: [{ type: 'disconnect', name: recipient.value }] });

byId('integrations').onclick = () => {
    if (!session) return;
    pause();
    const dialog = byId('integrationDialog');
    const { ranks = {}, balances = {}, lobbyCount = 0 } = environmentAt(tick).integrations;
    const name = recipient.value;
    dialog.querySelector('[role=alert]').textContent = '';
    byId('responseTick').textContent = 'Tick ' + tick;
    byId('responsePlayer').textContent = name;
    byId('playerResponses').hidden = byId('playerResponses').disabled = !name;
    byId('hudRank').value = Object.hasOwn(ranks, name) ? ranks[name] : '';
    byId('balance').value = Object.hasOwn(balances, name) ? balances[name] : '';
    byId('lobbyCount').value = lobbyCount;
    dialog.showModal();
};

byId('responses').onsubmit = event => {
    event.preventDefault();
    const current = environmentAt(tick).integrations;
    function update(values, value) {
        const entries = new Map(Object.entries(values ?? {}));
        if (recipient.value) {
            if (value === '') entries.delete(recipient.value);
            else entries.set(recipient.value, value);
        }
        return entries.size ? Object.fromEntries(entries) : undefined;
    }
    const balance = byId('balance');
    const integrations = {
        ranks: update(current.ranks, byId('hudRank').value.trim()),
        balances: update(current.balances, balance.value === '' ? '' : balance.valueAsNumber),
        lobbyCount: byId('lobbyCount').valueAsNumber
    };
    if (packageRequest) return applyScenarioEdit(byId('integrationDialog'), { integrations });
    submit('environment', { changes: [{ type: 'integrations', ...integrations }] });
};
