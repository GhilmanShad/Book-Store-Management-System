for (const cart of document.querySelectorAll('[data-cart]')) {
    const lines = cart.querySelector('[data-cart-lines]');
    const prototype = lines.firstElementChild.cloneNode(true);
    const add = cart.querySelector('[data-add]');
    const currency = new Intl.NumberFormat('en-PK', { style: 'currency', currency: 'PKR', minimumFractionDigits: 2, maximumFractionDigits: 2 });

    function money(cents) {
        return currency.formatToParts(cents / 100n).map(part =>
            part.type === 'fraction' ? (cents % 100n).toString().padStart(2, '0') : part.value
        ).join('');
    }

    function update() {
        let total = 0n;
        for (const row of lines.children) {
            const option = row.querySelector('select').selectedOptions[0];
            const quantity = row.querySelector('input');
            const copies = BigInt(/^[0-9]+$/.test(quantity.value) ? quantity.value : '0');
            const cents = BigInt((option?.dataset.price ?? '0.00').replace('.', ''));
            const subtotal = cents * copies;
            total += subtotal;
            if (option?.dataset.stock == null) quantity.removeAttribute('max');
            else quantity.max = option.dataset.stock;
            row.querySelector('[data-line-stock]').textContent = option?.dataset.stock == null ? '' : option.dataset.stock + ' in stock';
            row.querySelector('[data-line-total]').textContent = money(subtotal);
            row.querySelector('[data-remove]').hidden = lines.children.length === 1;
        }
        cart.querySelector('[data-cart-total]').textContent = money(total);
        add.disabled = lines.children.length >= 100;
    }

    add.hidden = false;
    cart.addEventListener('input', update);
    cart.addEventListener('click', event => {
        if (event.target.matches('[data-add]')) {
            const row = prototype.cloneNode(true);
            lines.append(row);
            row.querySelector('select').focus();
        } else if (event.target.matches('[data-remove]') && lines.children.length > 1) {
            event.target.closest('[data-cart-row]').remove();
            add.focus();
        }
        update();
    });
    async function refreshAvailability() {
        if (document.hidden || !cart.getClientRects().length) return;
        try {
            const response = await fetch(cart.dataset.availability, { cache: 'no-store' });
            if (!response.ok || response.redirected) return;
            const stock = new Map((await response.json()).map(item => [String(item.id), item]));
            for (const option of [...lines.querySelectorAll('option'), ...prototype.querySelectorAll('option')]) {
                const item = stock.get(option.value);
                if (!item) continue;
                option.dataset.stock = item.stock;
                const price = String(item.price).split('.');
                option.dataset.price = price[0] + '.' + (price[1] ?? '').padEnd(2, '0');
            }
            update();
        } catch {
            // Checkout still validates quantities and prices against locked stock.
        }
    }

    setInterval(refreshAvailability, 10000);
    update();
}
