// Run with node tools/rutube-progress.cjs. Exercises the shipped page without network access.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const html = fs.readFileSync(path.join(__dirname, '../app/src/playerPreview/assets/rutube.html'), 'utf8');
const script = html.split('<script>')[1].split('</script>')[0];

function openVideo(savedMs, mode = 'single') {
    const commands = [], messages = [], listeners = [];
    const frame = {postMessage: value => commands.push(JSON.parse(value))};
    const node = () => ({
        classList: {toggle() {}, remove() {}, add() {}},
        setAttribute() {}
    });
    const buttons = Array.from(html.matchAll(/data-key="(\w+)"/g), ([,key]) => ({
        ...node(), dataset: {key}, hidden: ['episodes', 'advance'].includes(key)
    }));
    const runtime = {
        document: {
            querySelector: key => key === 'iframe' ? {contentWindow: frame} : node(),
            querySelectorAll: () => buttons
        },
        window: {addEventListener: (_, fn) => listeners.push(fn)},
        setTimeout() {}, clearTimeout() {}
    };
    vm.runInNewContext(script.replace('__RESUME_MS__', String(savedMs)), runtime);
    const dispatch = event => listeners.forEach(fn => fn(event));
    dispatch({source: null, data: mode, ports: [{postMessage: value => messages.push(value)}]});
    const emit = (type, data = {}, origin = 'https://rutube.ru') =>
        dispatch({source: frame, origin, data: {type: 'player:' + type, data}});
    emit('ready');
    return {emit, messages, remote: runtime.remote,
        seeks: () => commands.filter(c => c.type === 'player:setCurrentTime').map(c => c.data.time)};
}

const held = openVideo(0);
held.emit('durationChange', {duration: 60});
held.emit('currentTime', {time: 4});
held.remote('next');
held.remote('next', true);
held.remote('next', true);
held.remote('prev', true);
held.remote('prev', true);
held.emit('adStart');
held.remote('next', true);
assert.deepEqual(held.seeks(), [14, 44, 60, 30, 0]);

const first = openVideo(0);
first.remote('episodes');
first.emit('currentTime', {time: 99}, 'https://invalid.example');
first.emit('currentTime', {time: 42.6});
first.emit('currentTime', {time: 42.9});
first.emit('changeState', {state: 'paused'});
assert.deepEqual(first.messages, ['position:42000', 'paused']);
assert.deepEqual(first.seeks(), []);

const resumed = openVideo(42000, 'series');
resumed.emit('adStart');
resumed.emit('currentTime', {time: 12});
resumed.emit('changeState', {state: 'ended'});
assert.deepEqual(resumed.seeks(), []);
assert(!resumed.messages.some(m => m !== 'ad'));
resumed.emit('adEnd');
resumed.emit('currentTime', {time: 0});
resumed.emit('currentTime', {time: 1});
resumed.emit('currentTime', {time: 43});
assert.deepEqual(resumed.seeks(), [42]);
assert.deepEqual(resumed.messages.filter(m => m.startsWith('position:')), ['position:43000']);
resumed.emit('changeState', {state: 'ended'});
resumed.emit('changeState', {state: 'ended'});
resumed.emit('currentTime', {time: 44});
assert.deepEqual(resumed.messages.filter(m => m !== 'ad'), ['position:43000', 'ended', 'advance']);

const shortened = openVideo(42000, 'last');
shortened.emit('durationChange', {duration: 30});
shortened.emit('currentTime', {time: 1});
shortened.emit('changeState', {state: 'ended'});
assert.deepEqual(shortened.seeks(), []);
assert.deepEqual(shortened.messages, ['position:1000', 'ended']);
console.log('PASS RUTUBE progress, resume, ads, stale events, completion and series advance');
