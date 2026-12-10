for (const cart of document.querySelectorAll('[data-cart]')) {
    const lines = cart.querySelector('[data-cart-lines]');
    const prototype = lines.firstElementChild.cloneNode(true);
    const add = cart.querySelector('[data-add]');
    const currency = new Intl.NumberFormat('en-PK', { style: 'currency', currency: 'PKR' });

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
            row.querySelector('[data-line-total]').textContent = currency.format(Number(subtotal) / 100);
            row.querySelector('[data-remove]').hidden = lines.children.length === 1;
        }
        cart.querySelector('[data-cart-total]').textContent = currency.format(Number(total) / 100);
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
    update();
}
