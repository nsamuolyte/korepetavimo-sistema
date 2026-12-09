/* Apply before styles are painted; keep the preference local to this browser. */
(() => {
    'use strict';
    const key = 'korepkes.theme';
    const root = document.documentElement;
    const valid = value => value === 'dark' || value === 'light';
    let theme = 'light';
    try {
        const saved = localStorage.getItem(key);
        if (valid(saved)) theme = saved;
    } catch (ignored) { /* Storage can be blocked; switching still works. */ }

    function apply(value) {
        theme = value;
        root.setAttribute('data-bs-theme', theme);
        document.querySelectorAll('[data-theme-switch]').forEach(button => {
            button.setAttribute('aria-checked', String(theme === 'dark'));
            button.title = theme === 'dark' ? 'Įjungti šviesią temą' : 'Įjungti tamsią temą';
        });
    }

    apply(theme);
    document.addEventListener('DOMContentLoaded', () => apply(theme), { once: true });
    document.addEventListener('click', event => {
        const button = event.target instanceof Element && event.target.closest('[data-theme-switch]');
        if (!button) return;
        apply(theme === 'dark' ? 'light' : 'dark');
        try { localStorage.setItem(key, theme); } catch (ignored) { /* Optional persistence. */ }
    });
    window.addEventListener('storage', event => {
        if (event.key === key || event.key === null) apply(valid(event.newValue) ? event.newValue : 'light');
    });
})();
