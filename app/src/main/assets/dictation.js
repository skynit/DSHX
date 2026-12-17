// 沿用网页原有编辑器。切换会话或编辑器被替换时，禁止写入旧录音。
(() => {
    let target;
    const session = () => JSON.parse(localStorage.getItem('dsh.sessions.current') || '{}').sessionId;
    const editor = () => document.querySelector('[data-composer-card] [data-composer-input][contenteditable="true"]');
    window.dshxInsertDraft = text => {
        if (!target || !target.session || target.session !== session() || target.input !== editor()) return false;
        const input = target.input;
        input.focus();
        const selection = window.getSelection();
        selection.selectAllChildren(input);
        selection.collapseToEnd();
        const inserted = document.execCommand('insertText', false, text);
        if (inserted) target = null;
        return inserted;
    };
    window.dshxSyncInput = () => {
        const input = editor();
        const card = input?.closest('[data-composer-card]');
        const controls = card?.querySelector('[data-slot="conversation.input.model"]')?.parentElement;
        const previous = document.getElementById('dshx-dictate');
        if (previous && previous.parentElement === controls) return;
        previous?.remove();
        if (!controls) return;
        const mic = document.createElement('a');
        mic.id = 'dshx-dictate';
        mic.href = 'dshx://dictate';
        mic.setAttribute('aria-label', '语音输入');
        mic.innerHTML = '<svg aria-hidden="true" width="21" height="21" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.75" stroke-linecap="round"><rect x="9" y="2" width="6" height="13" rx="3"/><path d="M5 10v2a7 7 0 0 0 14 0v-2m-7 9v3"/></svg>';
        mic.addEventListener('click', event => {
            if (!event.isTrusted || !session() || !editor()) { event.preventDefault(); return; }
            target = { session: session(), input: editor() };
        });
        controls.append(mic);
    };
})();
