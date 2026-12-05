(() => {
    const workspaces = Array.from(document.querySelectorAll('.desk-main > .workspace'));
    const navigation = document.querySelectorAll('.workspace-nav a');

    function showWorkspace(focusHeading) {
        const requested = window.location.hash.slice(1);
        if (requested === 'workspace-content') return;

        const active = workspaces.find(workspace => workspace.id === requested) || workspaces[0];
        for (const workspace of workspaces) {
            workspace.hidden = workspace !== active;
        }
        for (const link of navigation) {
            if (link.hash === '#' + active.id) {
                link.setAttribute('aria-current', 'location');
            } else {
                link.removeAttribute('aria-current');
            }
        }

        if (focusHeading) active.querySelector('h1, h2').focus({ preventScroll: true });
        window.scrollTo(0, 0);
    }

    showWorkspace(false);
    window.addEventListener('hashchange', () => showWorkspace(true));
})();
