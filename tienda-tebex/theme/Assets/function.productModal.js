/* One controller owns product dialogs and confirmed basket updates. No client price calculations. */
(function () {
    'use strict';
    const packageModal = document.querySelector('dialog[data-modal-type="package"]');
    const content = packageModal && packageModal.querySelector('.modal__content__box');
    const drawer = document.getElementById('tzCartDrawer');
    const backdrop = document.getElementById('tzCartOverlay');
    let previousFocus = null;
    let drawerFocus = null;
    let productRequest = null;
    let requestVersion = 0;
    let mutating = false;
    let drawerOpen = false;
    let drawerOverflow = '';
    let cartReceiveAnimation = null;

    // Feedback compartido por el carrito nativo y la selección de invitado.
    window.tzAnimateCartAdd = function (button) {
        if (window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches) return;
        const scope = button.closest('.package__modal, .tz-card, [data-market-product]') || button.parentElement;
        const image = scope && scope.querySelector('.tz-modal-img-wrap img, .tz-card-image-wrap img, .tz-market-card-art img');
        const target = document.querySelector('#tzOpenCartBtn .tz-header-cart-symbol') || document.getElementById('tzOpenCartBtn');
        if (!image || !target || !image.animate) return;
        const start = image.getBoundingClientRect(), end = target.getBoundingClientRect();
        if (!start.width || !start.height || !end.width || !end.height) return;
        const size = Math.min(100, start.width, start.height);
        const x = start.left + start.width / 2 - size / 2, y = start.top + start.height / 2 - size / 2;
        const dx = end.left + end.width / 2 - (x + size / 2), dy = end.top + end.height / 2 - (y + size / 2);
        document.querySelectorAll('[data-cart-flight]').forEach(node => node.remove());
        const flyer = document.createElement('img');
        flyer.src = image.currentSrc || image.src; flyer.alt = ''; flyer.setAttribute('aria-hidden', 'true'); flyer.dataset.cartFlight = '';
        flyer.style.cssText = 'position:fixed;pointer-events:none;object-fit:contain;z-index:2147483647;margin:0;opacity:1;border:0;background:transparent;max-width:none;';
        Object.assign(flyer.style, {left:x+'px',top:y+'px',width:size+'px',height:size+'px'});
        document.body.appendChild(flyer);
        const cleanup = () => flyer.remove();
        try {
            const animation = flyer.animate([
                {transform:'translate(0,0) scale(1)',opacity:1},
                {transform:'translate('+dx*.42+'px,'+(Math.min(dy*.35,-65))+'px) scale(.85)',opacity:.95,offset:.45},
                {transform:'translate('+dx+'px,'+dy+'px) scale(.18)',opacity:0}
            ], {duration:700,easing:'cubic-bezier(.3,.05,.55,1)',fill:'forwards'});
            const timer = setTimeout(cleanup,900);
            animation.finished.then(() => {
                clearTimeout(timer);
                const arrived = flyer.isConnected && target.isConnected;
                cleanup();
                if (!arrived || !target.animate || (window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches)) return;
                if (cartReceiveAnimation) cartReceiveAnimation.cancel();
                cartReceiveAnimation = target.animate([
                    {transform:'translateY(0) scale(1)'},
                    {transform:'translateY(2px) scale(1.08)',offset:.28},
                    {transform:'translateY(-3px) scale(.98)',offset:.62},
                    {transform:'translateY(0) scale(1)'}
                ], {duration:320,easing:'ease-out'});
                cartReceiveAnimation.finished.catch(() => {});
            }, () => {clearTimeout(timer);cleanup();});
        } catch (_) { cleanup(); }
    };

    function localURL(value) {
        const url = new URL(value, window.location.href);
        if (url.origin !== window.location.origin || url.username || url.password) throw new Error('Enlace de tienda no válido.');
        return url;
    }
    // Conservar únicamente el contexto de tema de Tebex, también en las lecturas del carrito.
    function basketURL(value) {
        const url = localURL(value), params = new URLSearchParams(location.search);
        params.forEach((value, key) => {
            if (/^(?:preview|preview_id|template|template_id|theme|theme_id|__preview)$/i.test(key) && !url.searchParams.has(key)) url.searchParams.set(key, value);
        });
        return url;
    }
    async function readPage(url, signal) {
        const controller=new AbortController();let timedOut=false;
        const cancel=()=>controller.abort();
        if(signal){if(signal.aborted)cancel();else signal.addEventListener('abort',cancel,{once:true});}
        const timer=setTimeout(()=>{timedOut=true;controller.abort();},12000);
        try{const response=await fetch(url,{credentials:'same-origin',cache:'no-store',signal:controller.signal}),body=await response.text();return {ok:response.ok,url:response.url,headers:response.headers,text:async()=>body};}
        catch(error){if(timedOut)throw new Error('Tebex está tardando en responder. Puedes volver a consultar esta página.');throw error;}
        finally{clearTimeout(timer);if(signal)signal.removeEventListener('abort',cancel);}
    }
    async function confirmedBasket(doc) {
        if (doc.querySelector('#tz-basket-state') && (!drawer || doc.querySelector('#tzCartDrawer .tz-cart-drawer-body') && doc.querySelector('#tzCartDrawer .tz-cart-drawer-footer'))) return doc;
        // Algunas respuestas de añadir solo contienen la confirmación de Tebex.
        // Leer el carrito no repite la operación ni añade unidades adicionales.
        const response = await readPage(basketURL('/checkout/basket').href);
        if (!response.ok) throw new Error('No se pudo consultar el carrito. Revisa su contenido antes de reintentar.');
        const next = new DOMParser().parseFromString(await response.text(), 'text/html');
        if (!next.querySelector('#tz-basket-state')) throw new Error('No se pudo confirmar el cambio. Revisa el carrito; no se ha repetido la petición.');
        return next;
    }
    // Copiar HTML recibido sin reactivar código, URLs ejecutables ni formularios externos.
    function safeClone(source, description = false) {
        const copy = document.importNode(source, true);
        const blocked = new Set(['SCRIPT','STYLE','LINK','META','BASE','OBJECT','EMBED','SVG','MATH','NOSCRIPT']);
        const textTags = new Set(['DIV','SPAN','P','BR','HR','H1','H2','H3','H4','H5','H6','STRONG','B','EM','I','U','S','SMALL','UL','OL','LI','TABLE','THEAD','TBODY','TFOOT','TR','TH','TD','CAPTION','BLOCKQUOTE','PRE','CODE','A','IMG','SUP','SUB']);
        const nodes = [copy, ...copy.querySelectorAll('*')];
        for (const node of nodes) {
            if (node.nodeType !== 1) continue;
            const tag=node.tagName.toUpperCase();
            if (blocked.has(tag) || tag === 'IFRAME' && (description || !node.hasAttribute('data-pet-frame'))) { node.remove(); continue; }
            if (description && !textTags.has(tag)) { node.replaceWith(...node.childNodes); continue; }
            for (const attr of Array.from(node.attributes)) {
                const key = attr.name.toLowerCase(), value = attr.value;
                if (key.startsWith('on') || key.includes(':') || ['srcdoc','srcset','formaction','formtarget','autofocus','ping'].includes(key) || description && (key === 'id' || key === 'name' || key.startsWith('data-'))) { node.removeAttribute(attr.name); continue; }
                if (key === 'style' && /(?:url\s*\(|expression\s*\(|@import|[\\<>])/i.test(value)) { node.removeAttribute(attr.name); continue; }
                if (['href','src','action','poster'].includes(key)) {
                    try {
                        const url = new URL(value, location.href), image = key === 'src' && tag === 'IMG';
                        const safe = !url.username && !url.password && (url.origin === location.origin && ['http:','https:'].includes(url.protocol) || url.protocol === 'https:' || key === 'href' && ['mailto:','tel:'].includes(url.protocol) || image && /^data:image\/(?:png|jpeg|gif|webp);base64,/i.test(value));
                        if (!safe || key === 'action' && url.origin !== location.origin) node.removeAttribute(attr.name);
                    } catch (_) { node.removeAttribute(attr.name); }
                }
            }
            if (tag === 'IFRAME') { node.removeAttribute('src'); node.setAttribute('sandbox','allow-scripts allow-same-origin'); }
            if (tag === 'A' && node.getAttribute('target') === '_blank') node.setAttribute('rel','noopener noreferrer');
        }
        return copy;
    }
    function initDescriptions(scope) {
        scope.querySelectorAll('[data-tz-description]').forEach(node => {
            const parsed = new DOMParser().parseFromString(node.getAttribute('data-tz-description') || '', 'text/html');
            const safe = safeClone(parsed.body, true), fragment = document.createDocumentFragment();
            while (safe.firstChild) fragment.appendChild(safe.firstChild);
            node.replaceWith(fragment);
        });
    }
    function focusable(root) {
        return Array.from(root.querySelectorAll('a[href], button:not([disabled]), input:not([type="hidden"]):not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex="0"]')).filter(el => !el.closest('[hidden], [inert]') && el.getClientRects().length);
    }
    const registeredPets = new Set(['calabaza_flotante','mini_guerrero','ghostface','michael_myers']);
    const petViewers = new WeakMap(), livePetMedia = new Set();
    function initPetViewers(scope) {
        scope.querySelectorAll('[data-pet-media]').forEach(media => {
            if (petViewers.has(media) || !registeredPets.has(media.dataset.petId)) return;
            const frame = media.querySelector('[data-pet-frame]');
            const fallback = media.querySelector('[data-pet-fallback]');
            const toggle = media.querySelector('[data-pet-toggle]');
            if (!frame || !fallback || !toggle) return;
            let url;
            try {
                url = new URL(media.dataset.petBase);
                if (url.protocol !== 'https:' || url.username || url.password) return;
            } catch (_) { return; }
            url.searchParams.set('pet', media.dataset.petId);
            url.searchParams.set('embed', '1');
            url.searchParams.set('hud', '0');
            url.searchParams.delete('zoom');
            url.searchParams.delete('skin');
            if (window.matchMedia && window.matchMedia('(prefers-reduced-motion:reduce)').matches) url.searchParams.set('autorotate','0');
            if (media.dataset.petId === 'mini_guerrero' && /^[A-Za-z0-9_]{3,16}$/.test(media.dataset.petSkin || '')) url.searchParams.set('skin',media.dataset.petSkin);
            let timer = 0, active = false, destroyed = false;
            let visibilityObserver = null;
            const catalogCard = media.hasAttribute('data-pet-catalog');
            const hoverTarget = catalogCard ? (media.closest('[data-market-product]') || media) : null;
            const finePointer = window.matchMedia && window.matchMedia('(hover:hover) and (pointer:fine)').matches;
            function stopFrame() {
                active = false; clearTimeout(timer); timer = 0;
                frame.removeAttribute('src'); frame.hidden = true;
            }
            function showImage() {
                stopFrame(); fallback.hidden = false;
                media.dataset.petState = 'image';media.removeAttribute('aria-busy');
                toggle.textContent = 'Ver 3D';
            }
            function startViewer() {
                if (destroyed) return;
                stopFrame(); active = true;
                // La imagen permanece visible mientras el iframe confirma su arranque.
                fallback.hidden = false; frame.hidden = false;
                frame.style.opacity = '0';frame.style.pointerEvents = 'none';
                frame.loading = 'eager';media.dataset.petState = 'loading';media.setAttribute('aria-busy','true');
                toggle.textContent = 'Ver imagen';
                timer = setTimeout(showImage,15000);
                frame.src = url.href;
            }
            function onMessage(event) {
                if (!active || destroyed || event.origin !== url.origin || event.source !== frame.contentWindow) return;
                const data = event.data;
                if (!data || data.type !== 'thunderpets-viewer' || data.pet !== media.dataset.petId) return;
                if (data.status === 'error') { showImage(); return; }
                if (data.status !== 'ready' || !['3d','2d'].includes(data.mode)) return;
                clearTimeout(timer);timer = 0;
                media.dataset.petState = data.mode;media.removeAttribute('aria-busy');
                frame.style.opacity = '1';frame.style.pointerEvents = 'auto';
                fallback.hidden = true;toggle.textContent = 'Ver imagen';
            }
            function onToggle() { if (active) showImage(); else startViewer(); }
            function onPointerEnter(event) { if (event.pointerType !== 'touch' && !active) startViewer(); }
            function onPointerLeave() { if (active) showImage(); }
            function onError() { if (active) showImage(); }
            window.addEventListener('message',onMessage);
            frame.addEventListener('error',onError);
            toggle.addEventListener('click',onToggle);
            livePetMedia.add(media);
            petViewers.set(media,{dispose() {
                destroyed = true;showImage();toggle.hidden = true;
                if (visibilityObserver) visibilityObserver.disconnect();
                if (hoverTarget) {hoverTarget.removeEventListener('pointerenter',onPointerEnter);hoverTarget.removeEventListener('pointerleave',onPointerLeave);}
                window.removeEventListener('message',onMessage);
                frame.removeEventListener('error',onError);
                toggle.removeEventListener('click',onToggle);
                petViewers.delete(media);livePetMedia.delete(media);
            }});
            toggle.hidden = catalogCard && finePointer;
            if (catalogCard) {
                // La imagen frontal es el estado inicial. No se carga WebGL hasta interactuar.
                showImage();
                hoverTarget.addEventListener('pointerenter',onPointerEnter);
                hoverTarget.addEventListener('pointerleave',onPointerLeave);
                if ('IntersectionObserver' in window) {
                    visibilityObserver = new IntersectionObserver(entries => {
                        entries.forEach(entry => {if (!entry.isIntersecting && active) showImage();});
                    });
                    visibilityObserver.observe(media);
                }
            } else startViewer();
        });
    }
    function disposePetViewers(scope) {
        if (!scope) return;
        scope.querySelectorAll('[data-pet-media]').forEach(media => {
            const viewer = petViewers.get(media);if (viewer) viewer.dispose();
        });
    }

    function closeModal() {
        requestVersion++;
        if (productRequest) productRequest.abort();
        disposePetViewers(content);
        const opened = Array.from(document.querySelectorAll('dialog[data-modal-type][open]'));
        opened.forEach(modal => modal.close());
        document.body.removeAttribute('data-modal-opened');
        if (opened.length && previousFocus && previousFocus.isConnected) previousFocus.focus();
        previousFocus = null;
    }
    function openDrawer() {
        if (!drawer || !backdrop) { window.location.assign('/checkout/basket'); return; }
        if (drawerOpen) return;
        if (window.tzCloseLoginModal) window.tzCloseLoginModal();
        closeModal();
        drawerFocus = document.activeElement;
        drawerOverflow = document.body.style.overflow;
        drawerOpen = true;
        drawer.hidden = false; drawer.inert = false; backdrop.hidden = false;
        requestAnimationFrame(() => { if (drawerOpen) { drawer.classList.add('is-active'); backdrop.classList.add('is-active'); } });
        document.body.style.overflow = 'hidden';
        const first = drawer.querySelector('#tzCartCloseBtn');
        if (first) first.focus();
    }
    function closeDrawer() {
        if (!drawer || !backdrop || !drawerOpen) return;
        drawerOpen = false;
        drawer.classList.remove('is-active'); backdrop.classList.remove('is-active');
        drawer.inert = true; drawer.hidden = true; backdrop.hidden = true;
        document.body.style.overflow = drawerOverflow;
        if (drawerFocus && drawerFocus.isConnected) drawerFocus.focus();
    }
    function openLogin() {
        closeModal(); closeDrawer();
        if (typeof window.tzOpenLoginModal === 'function') window.tzOpenLoginModal();
        else window.location.assign('/login');
    }
    function report(text, root) {
        const scope = root || (packageModal && packageModal.open ? content : null) || document.querySelector('[data-market-root]') || document.body;
        let message = scope.querySelector('[data-tz-error]');
        if (!message) {
            message = document.createElement('div'); message.dataset.tzError = '';
            message.className = 'tz-theme-error'; message.setAttribute('role', 'alert');
            scope.appendChild(message);
        }
        message.replaceChildren();
        const paragraph = document.createElement('p'); paragraph.textContent = text;
        message.appendChild(paragraph);
        const link = document.createElement('a'); link.href = '/checkout/basket'; link.textContent = 'Revisar mi carrito';
        message.appendChild(link);
    }
    function quantity(root, id) {
        const state = root.querySelector('#tz-basket-state');
        if (!state) return 0;
        const row = Array.from(state.querySelectorAll('[data-basket-package]')).find(el => el.dataset.basketPackage === id);
        return row ? parseInt(row.dataset.quantity, 10) || 0 : 0;
    }
    function syncBasket(doc) {
        const state = doc.querySelector('#tz-basket-state');
        if (!state) throw new Error('No se recibió el estado confirmado del carrito.');
        const currentUser=document.getElementById('tz-basket-state')?.dataset.user?.trim(),nextUser=state.dataset.user?.trim();
        if(currentUser && nextUser && currentUser!==nextUser)throw new Error('La cuenta ha cambiado. Recarga la tienda antes de continuar.');
        const replacements = [];
        if (drawer) {
            const incoming = doc.getElementById('tzCartDrawer');
            if (!incoming) throw new Error('No se pudo actualizar el resumen del carrito.');
            ['.tz-cart-drawer-body', '.tz-cart-drawer-footer'].forEach(selector => {
                const next = incoming.querySelector(selector), current = drawer.querySelector(selector);
                if (!next || !current) throw new Error('El resumen recibido está incompleto. Revisa tu carrito.');
                replacements.push([current, safeClone(next)]);
            });
        }
        // Validar la respuesta completa antes de cambiar el estado mostrado.
        const old = document.getElementById('tz-basket-state');
        if (old) old.replaceWith(safeClone(state));
        replacements.forEach(([current, next]) => current.replaceWith(next));
        document.querySelectorAll('[data-tz-cart-total], #tzNavCartPriceVal, #tzDrawerTotalPrice').forEach(el => {
            el.textContent = state.dataset.totalDisplay;
        });
        const count = Array.from(state.querySelectorAll('[data-quantity]')).reduce((sum, el) => sum + (parseInt(el.dataset.quantity, 10) || 0), 0);
        if (window.tzUpdateCartCount) window.tzUpdateCartCount(count);
        // If an ident changed, a previously rendered payment component must be refreshed before paying.
        const payment = document.getElementById('tebex-checkout');
        if (payment && state.dataset.ident) payment.setAttribute('ident', state.dataset.ident);
        document.dispatchEvent(new CustomEvent('thunder:basket-updated'));
    }
    async function openPackage(value, trigger) {
        const url = localURL(value);
        if (!packageModal || !content || typeof packageModal.showModal !== 'function') {
            window.location.assign(url.href); return;
        }
        if (productRequest) productRequest.abort();
        const version = ++requestVersion;
        productRequest = new AbortController();
        previousFocus = trigger || document.activeElement;
        disposePetViewers(content);
        content.replaceChildren();
        packageModal.removeAttribute('aria-labelledby');
        const loading = document.createElement('p'); loading.className = 'tz-theme-error'; loading.textContent = 'Cargando detalles del paquete…'; content.appendChild(loading);
        if (!packageModal.open) packageModal.showModal();
        document.body.setAttribute('data-modal-opened', '');
        try {
            const response = await readPage(url.href,productRequest.signal);
            if (!response.ok) throw new Error('No se pudo cargar el paquete. Puedes intentarlo de nuevo.');
            const doc = new DOMParser().parseFromString(await response.text(), 'text/html');
            if (version !== requestVersion || !packageModal.open) return;
            const fragment = doc.querySelector('.package__modal');
            if (!fragment) throw new Error('Este paquete no está disponible.');
            const style = doc.querySelector('style[data-tz-package-style]');
            if (style && !document.getElementById('tz-package-style')) {
                const copy = document.importNode(style, true); copy.id = 'tz-package-style'; document.head.appendChild(copy);
            }
            initDescriptions(fragment);
            content.replaceChildren(safeClone(fragment));
            initPetViewers(content);
            const title = content.querySelector('.tz-modal-pkg-name');
            if (title) { title.id = 'tz-active-package-title'; packageModal.setAttribute('aria-labelledby', title.id); }
            const close = content.querySelector('.modal__content--close');
            if (close) close.focus();
        } catch (error) {
            if (error.name === 'AbortError' || version !== requestVersion) return;
            content.replaceChildren();
            const close = document.createElement('button'); close.type = 'button'; close.className = 'modal__content--close'; close.textContent = 'Cerrar'; content.appendChild(close);
            report(error.message, content); close.focus();
        }
    }
    function nativeOptions(doc, responseURL, trigger, id, before) {
        const original = doc.querySelector('form.store-product-options, .store-product-options form');
        if (!original) return false;
        if (!packageModal || !content || typeof packageModal.showModal !== 'function') { report('Este paquete requiere opciones. Abre Ver contenido para revisarlas.'); return true; }
        const form = safeClone(original);
        form.querySelectorAll('script').forEach(node => node.remove());
        form.classList.add('tz-inline-product-options');
        const action = new URL(original.getAttribute('action') || responseURL, responseURL);
        if (action.origin !== location.origin || action.username || action.password || !/^\/checkout\/packages\/add\/[^/]+\/(single|subscribe)\/?$/.test(action.pathname)) throw new Error('El formulario de opciones no pertenece a esta compra.');
        form.setAttribute('action',action.href);
        const close = document.createElement('button'); close.type = 'button'; close.className = 'tz-close-modal-btn'; close.textContent = 'Cerrar';
        const title = document.createElement('h2'); title.textContent = 'Opciones del paquete';
        const message=doc.querySelector('[data-tz-message]');content.replaceChildren(close,title,...(message && message.textContent.trim()?[safeClone(message)]:[]),form); previousFocus = trigger;
        if (!packageModal.open) packageModal.showModal();
        document.body.setAttribute('data-modal-opened', '');
        form.addEventListener('submit', async event => {
            event.preventDefault(); if (mutating || !HTMLFormElement.prototype.reportValidity.call(form)) return;
            mutating = true; form.setAttribute('aria-busy', 'true');
            try {
                const method = (form.getAttribute('method') || 'get').toUpperCase(), data = new FormData(form), url = new URL(form.getAttribute('action'),location.href), options = {method,credentials:'same-origin',cache:'no-store'};
                if (!['GET','POST'].includes(method)) throw new Error('El método del formulario de opciones no es válido.');
                if (event.submitter && event.submitter.name) data.append(event.submitter.name,event.submitter.value);
                if (method === 'GET') data.forEach((value,key) => url.searchParams.append(key,String(value)));
                else options.body = form.getAttribute('enctype') === 'multipart/form-data' ? data : new URLSearchParams(Array.from(data.entries()));
                const response = await fetch(url.href, options);
                if (!response.ok) throw new Error('No se pudo confirmar el paquete. Revisa las opciones.');
                let next = new DOMParser().parseFromString(await response.text(),'text/html');
                if (nativeOptions(next,response.url || url.href,trigger,id,before)) return;
                if (response.headers.get('x-package-action-status')?.toLowerCase()==='failed') {const message=next.querySelector('[data-tz-message]');throw new Error(message?message.textContent.trim():'Tebex no pudo añadir el paquete.');}
                next = await confirmedBasket(next);
                if (!quantity(next,id)) { const message=next.querySelector('[data-tz-message]');throw new Error(message ? message.textContent.trim() : 'Tebex no añadió el paquete. Revisa sus requisitos.'); }
                syncBasket(next); closeModal(); if (quantity(next,id)>before) window.tzAnimateCartAdd(trigger);
            } catch (error) { report(error.message,form); }
            finally { mutating=false;form.removeAttribute('aria-busy'); }
        });
        (form.querySelector('input:not([type=hidden]),select,button') || close).focus();
        return true;
    }
    async function addToBasket(button) {
        const url = basketURL(button.dataset.addUrl || button.href);
        const current = document.getElementById('tz-basket-state');
        // La selección anónima no debe tocar las rutas de compra de Tebex.
        // Este control no depende de que se ejecute el listener de captura.
        if (!current || !String(current.dataset.user || '').trim()) {
            if (!window.tzGuestCart && document.readyState === 'loading') {
                await new Promise(resolve => document.addEventListener('DOMContentLoaded', resolve, { once: true }));
                return addToBasket(button);
            }
            if (window.tzGuestCart && typeof window.tzGuestCart.add === 'function') window.tzGuestCart.add(button);
            else report('No se ha cargado el carrito de invitado. Recarga la página después de guardar los archivos de la actualización.', button.closest('.tz-market-card, .package__modal') || drawer);
            return;
        }
        if (button.hasAttribute('data-cart-modal-login')) { openLogin(); return; }
        const match = url.pathname.match(/^\/checkout\/packages\/add\/([^/]+)\/(single|subscribe)$/);
        if (!match) { report('El enlace para añadir este paquete no es válido.'); return; }
        if (mutating) return;
        const id = decodeURIComponent(match[1]);
        const before = quantity(document, id);
        const scope = button.closest('.package__modal, .tz-card, .tz-market-card') || button.parentElement;
        mutating = true; button.setAttribute('aria-busy', 'true');
        if ('disabled' in button) button.disabled = true;
        try {
            const response = await fetch(url.href, { credentials: 'same-origin', cache: 'no-store' });
            if (!response.ok) throw new Error('Tebex no confirmó la operación. Revisa el carrito antes de reintentar.');
            let doc = new DOMParser().parseFromString(await response.text(), 'text/html');
            const message = doc.querySelector('[data-tz-message]');
            const returned = doc.getElementById('tz-basket-state');
            if (returned && !String(returned.dataset.user || '').trim() && !quantity(doc, id) && window.tzGuestCart && typeof window.tzGuestCart.add === 'function') {
                // La sesión puede haber caducado: el servidor confirma que no añadió nada.
                syncBasket(doc);window.tzGuestCart.add(button);return;
            }
            if (nativeOptions(doc,response.url || url.href,button,id,before)) return;
            if (response.headers.get('x-package-action-status')?.toLowerCase() === 'failed') throw new Error(message ? message.textContent.trim() : 'No se pudo añadir este paquete.');
            doc = await confirmedBasket(doc);
            const state = doc.querySelector('#tz-basket-state');
            if (!state) throw new Error('No se pudo confirmar el cambio. Revisa el carrito; no se ha repetido la petición.');
            const after = quantity(doc, id);
            if (!after) throw new Error(message ? message.textContent.trim() : 'El paquete no se añadió. Consulta sus opciones o requisitos.');
            syncBasket(doc);
            if (after > before) window.tzAnimateCartAdd(button);
        } catch (error) {
            report(error.message, scope);
        } finally {
            mutating = false; button.removeAttribute('aria-busy');
            if ('disabled' in button) button.disabled = false;
        }
    }
    function openGift(button) {
        const url=localURL(button.dataset.marketGift);
        if(!/^\/checkout\/packages\/add\/[^/]+\/(single|subscribe)\/gift$/.test(url.pathname))return;
        let dialog=document.querySelector('[data-market-gift-dialog]');
        if(!dialog){
            dialog=document.createElement('dialog');dialog.className='tz-market-gift-dialog';dialog.dataset.marketGiftDialog='';
            dialog.setAttribute('aria-labelledby','tz-market-gift-title');
            dialog.innerHTML='<form method="get"><button type="button" class="tz-market-gift-close" aria-label="Cerrar">×</button><h2 id="tz-market-gift-title">Regalar paquete</h2><p data-gift-name></p><label for="tz-market-gift-name">Nombre del destinatario</label><input id="tz-market-gift-name" name="username" required maxlength="32" autocomplete="off" placeholder="Nick de Minecraft"><button class="tz-market-buy" type="submit">Continuar con el regalo</button></form>';
            document.body.appendChild(dialog);
            dialog.querySelector('.tz-market-gift-close').addEventListener('click',()=>dialog.close());
            dialog.addEventListener('click',event=>{if(event.target===dialog)dialog.close();});
            dialog.addEventListener('close',()=>{if(dialog._trigger)dialog._trigger.focus();});
            dialog.querySelector('form').addEventListener('submit',event=>{
                const input=dialog.querySelector('input');input.value=input.value.trim();
                if(!/^(?:\.)?[A-Za-z0-9_ ]{1,32}$/.test(input.value)){event.preventDefault();input.setCustomValidity('Introduce un nick de Minecraft válido.');input.reportValidity();}
            });
            dialog.querySelector('input').addEventListener('input',event=>event.target.setCustomValidity(''));
        }
        dialog._trigger=button;dialog.querySelector('form').action=url.href;
        dialog.querySelector('[data-gift-name]').textContent=button.dataset.packageName || '';
        dialog.querySelector('input').value='';dialog.showModal();dialog.querySelector('input').focus();
    }
    document.addEventListener('click', event => {
        if (event.defaultPrevented || event.button !== 0 || event.ctrlKey || event.metaKey || event.shiftKey || event.altKey || !(event.target instanceof Element)) return;
        const target = event.target;
        const gift=target.closest('[data-market-gift]');
        if(gift){event.preventDefault();openGift(gift);return;}
        const close = target.closest('.modal__content--close, .tz-close-modal-btn, .tz-close-btn');
        if (close && close.closest('dialog[open]')) { event.preventDefault(); closeModal(); return; }
        if (target.closest('#tzOpenCartBtn')) { event.preventDefault(); openDrawer(); return; }
        if (target.closest('#tzCartCloseBtn') || target === backdrop) { event.preventDefault(); closeDrawer(); return; }
        const add = target.closest('.tz-btn-add-cart[data-add-url], .tz-market-quick-cart[data-add-url]');
        if (add) { event.preventDefault(); addToBasket(add).catch(error => report(error.message)); return; }
        if (target.closest('#tzCartRequireLoginBtn, [data-cart-modal-login]')) { event.preventDefault(); openLogin(); return; }
        const product = target.closest('.triplezone__toogle--modal[data-remote]');
        if (product) { event.preventDefault(); openPackage(product.dataset.remote, product).catch(error => report(error.message)); return; }
        const modalButton = target.closest('[data-modal-toggler]');
        if (modalButton) {
            const modal = Array.from(document.querySelectorAll('dialog[data-modal-type]')).find(el => el.dataset.modalType === modalButton.dataset.modalToggler);
            if (modal && typeof modal.showModal === 'function') { event.preventDefault(); previousFocus = modalButton; modal.showModal(); modal.removeAttribute('data-loading-modal'); }
        }
    });
    document.querySelectorAll('dialog[data-modal-type]').forEach(modal => {
        modal.addEventListener('click', event => { if (event.target === modal) closeModal(); });
        modal.addEventListener('cancel', event => { event.preventDefault(); closeModal(); });
    });
    document.addEventListener('keydown', event => {
        // El dialog nativo de condiciones gestiona su propio foco y Escape.
        if (document.querySelector('.tz-rewards-dialog[open]')) return;
        if (event.key === 'Escape' && drawer && !drawer.hidden) { event.preventDefault(); closeDrawer(); }
        if (event.key === 'Tab' && drawer && !drawer.hidden) {
            const controls = focusable(drawer); if (!controls.length) return;
            if (!drawer.contains(document.activeElement)) { event.preventDefault(); controls[0].focus(); }
            else if (event.shiftKey && document.activeElement === controls[0]) { event.preventDefault(); controls[controls.length - 1].focus(); }
            else if (!event.shiftKey && document.activeElement === controls[controls.length - 1]) { event.preventDefault(); controls[0].focus(); }
        }
    });
    document.addEventListener('error', event => {
        const image = event.target;
        if (image instanceof HTMLImageElement && image.src.includes('minotar.net') && !image.dataset.fallbackUsed) {
            image.dataset.fallbackUsed = 'true'; image.src = 'https://minotar.net/avatar/MHF_Question/48';
        }
    }, true);
    document.addEventListener('thunder:catalog-updated',function(event){
        livePetMedia.forEach(media=>{if(!media.isConnected)petViewers.get(media)?.dispose();});
        if (event.detail && event.detail.root instanceof Element) initPetViewers(event.detail.root);
    });
    initDescriptions(document);
    initPetViewers(document);
    if (packageModal) packageModal.addEventListener('close',function(){disposePetViewers(content);});
    window.addEventListener('pagehide',function(){disposePetViewers(document);});
    window.addEventListener('pageshow',function(event){if(event.persisted)initPetViewers(document);});
    window.closeModal = closeModal;
    window.tzCloseModal = closeModal;
    window.tzOpenCartDrawer = openDrawer;
    window.tzCloseCartDrawer = closeDrawer;
    window.tzSyncBasket = syncBasket;
})();
