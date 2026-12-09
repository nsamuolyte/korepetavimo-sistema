'use strict';
const form = document.getElementById('assistant-form');
const conversation = document.getElementById('conversation');
const statusText = document.getElementById('assistant-status');
const question = document.getElementById('question');
const send = form.querySelector('button');

function bubble(text, own, sources = []) {
    const el = document.createElement('div');
    el.className = own ? 'bg-primary text-white rounded p-3 align-self-end' : 'bg-light border rounded p-3 align-self-start';
    el.style.maxWidth = '90%';
    const content = document.createElement('div');
    content.style.whiteSpace = 'pre-wrap';
    content.textContent = text;
    el.append(content);
    if (sources.length) {
        const heading = document.createElement('strong');
        heading.textContent = 'Šaltiniai';
        heading.className = 'd-block mt-2';
        el.append(heading);
        for (const source of sources) {
            const item = document.createElement('div');
            if (source.materialId != null) {
                const link = document.createElement('a');
                link.href = '/files/materials/' + encodeURIComponent(source.materialId);
                link.textContent = `[${source.label}] ${source.title}`;
                item.append(link);
            } else {
                const link = document.createElement('a');
                link.href = '/learning/progress#note-' + encodeURIComponent(source.noteId);
                link.textContent = `[${source.label}] Pažangos pastaba: ${source.title}`;
                item.append(link);
            }
            if (source.evidence) {
                const quote = document.createElement('small');
                quote.className = 'd-block text-muted';
                quote.textContent = 'Ištrauka: ' + source.evidence;
                item.append(quote);
            }
            el.append(item);
        }
    }
    conversation.append(el);
    conversation.scrollTop = conversation.scrollHeight;
}

form.addEventListener('submit', async (event) => {
    event.preventDefault();
    const text = question.value.trim();
    if (!text || send.disabled) return;
    const data = new URLSearchParams(new FormData(form));
    bubble(text, true);
    question.value = '';
    send.disabled = true;
    statusText.textContent = 'Ruošiamas atsakymas...';
    try {
        const response = await fetch(form.action, {method: 'POST', body: data, headers: {'Accept': 'application/json'}, signal: AbortSignal.timeout(15000), cache: 'no-store'});
        if (response.redirected || !response.headers.get('content-type')?.includes('application/json')) {
            throw new Error('Sesija nebegalioja arba serveris negrąžino JSON');
        }
        const answer = await response.json();
        bubble(answer.text || 'DI paslauga šiuo metu nepasiekiama.', false, answer.sources || []);
        if (!response.ok && !question.value) question.value = text;
    } catch (error) {
        if (!question.value) question.value = text;
        bubble('Nepavyko gauti atsakymo. Patikrinkite ryšį ir prisijungimą.', false);
    } finally {
        send.disabled = false;
        statusText.textContent = '';
        question.focus();
    }
});

const indexStatus = document.getElementById('index-status');
let checkingStatus = false;
async function refreshIndexStatus() {
    if (document.hidden || checkingStatus) return;
    checkingStatus = true;
    try {
        const response = await fetch('/learning/assistant/status', {headers: {'Accept': 'application/json'}, cache: 'no-store', signal: AbortSignal.timeout(4000)});
        if (response.headers.get('content-type')?.includes('application/json')) {
            const body = await response.json();
            if (typeof body.status === 'string') indexStatus.textContent = body.status;
        }
    } catch (error) {
        // Ankstesnė būsena lieka matoma, kol ryšys atsistato.
    } finally { checkingStatus = false; }
}
setInterval(refreshIndexStatus, 5000);
