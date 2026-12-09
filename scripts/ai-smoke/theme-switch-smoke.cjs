// Run with Node.js: node scripts/ai-smoke/theme-switch-smoke.cjs
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const path = require('node:path');
const code = fs.readFileSync(path.join(__dirname, '../../src/main/resources/static/js/theme-switch.js'), 'utf8');
function start(saved, blocked = false) {
    const attrs = {}, buttonAttrs = {}, handlers = {}, events = {};
    class Element { closest(selector) { return selector === '[data-theme-switch]' ? this : null; } }
    const button = new Element();
    button.setAttribute = (key, value) => buttonAttrs[key] = value;
    const storage = { getItem() { if (blocked) throw Error('blocked'); return saved; }, setItem(key, value) { if (blocked) throw Error('blocked'); saved = value; } };
    const document = { documentElement: {setAttribute: (key, value) => attrs[key] = value}, querySelectorAll: () => [button], addEventListener: (key, callback) => handlers[key] = callback };
    vm.runInNewContext(code, {document, localStorage: storage, Element, window: { addEventListener: (key, callback) => events[key] = callback }});
    handlers.DOMContentLoaded();
    return { mode: () => attrs['data-bs-theme'], checked: () => buttonAttrs['aria-checked'], saved: () => saved, click: () => handlers.click({target: button}), storage: (key, newValue) => events.storage({key, newValue}) };
}
let a = start(null); assert.equal(a.mode(), 'light'); assert.equal(a.checked(), 'false');
a.click(); assert.equal(a.mode(), 'dark'); assert.equal(a.checked(), 'true'); assert.equal(a.saved(), 'dark');
a = start(a.saved()); assert.equal(a.mode(), 'dark'); a.click(); assert.equal(a.mode(), 'light'); assert.equal(a.saved(), 'light');
a.storage('korepkes.theme', 'dark'); assert.equal(a.mode(), 'dark'); a.storage('other', 'light'); assert.equal(a.mode(), 'dark');
a.storage('korepkes.theme', 'invalid'); assert.equal(a.mode(), 'light'); a.storage(null, null); assert.equal(a.mode(), 'light');
a = start('invalid'); assert.equal(a.mode(), 'light');
a = start(null, true); a.click(); assert.equal(a.mode(), 'dark'); a.click(); assert.equal(a.mode(), 'light');
console.log('PASS: default, toggle, ARIA, persistence, reload, cross-tab, invalid value, blocked storage');
