(function () {
  'use strict';
  document.addEventListener('visibilitychange',function(){var root=document.querySelector('[data-market-root]');if(root)root.classList.toggle('tz-market-banners-paused',document.hidden);});
  var bannersObserved=new WeakSet(),bannerObserver=null;
  function initialize(){
  var root = document.querySelector('[data-market-root]');
  if(window.thunderEnsureCatalogHeading)window.thunderEnsureCatalogHeading(root);
  // Decoración posterior: ningún error en la cabecera debe impedir publicar los productos.
  if(root){
    var eventTemplate=root.querySelector('template[data-market-halloween-header]');
    if(eventTemplate && eventTemplate.content){
      root.querySelectorAll('[data-market-section]').forEach(function(section){
        if(section.dataset.marketParent || !section.querySelector('[data-market-theme="halloween"]'))return;
        var heading=section.querySelector('.tz-market-section-heading');
        if(!heading || heading.classList.contains('tz-market-event-header'))return;
        try{
          var fragment=eventTemplate.content.cloneNode(true),title=fragment.querySelector('h2');
          if(!title || !fragment.querySelector('.tz-market-event-copy'))return;
          title.id=section.getAttribute('aria-labelledby') || section.id+'-title';
          var categoryArt=heading.querySelector(':scope > .tz-market-banner-illustration');
          heading.replaceChildren(fragment);if(categoryArt)heading.appendChild(categoryArt);
          heading.classList.add('tz-market-event-header');section.classList.add('tz-market-section--halloween');
        }catch(error){console.warn('No se pudo aplicar la cabecera de Halloween.',error);}
      });
    }
  }
  if(root){
    if(!bannerObserver && 'IntersectionObserver' in window)bannerObserver=new IntersectionObserver(function(entries){entries.forEach(function(entry){entry.target.classList.toggle('is-banner-visible',entry.isIntersecting);});},{rootMargin:'100px 0px'});
    root.querySelectorAll('[data-market-category-banner]').forEach(function(banner){if(bannersObserved.has(banner))return;bannersObserved.add(banner);if(bannerObserver)bannerObserver.observe(banner);else banner.classList.add('is-banner-visible');});
  }
  document.querySelectorAll('[data-event-countdown]').forEach(function(clock) {
    var endText = clock.dataset.eventEnd || '', startText = clock.dataset.eventStart || '';
    var explicitZone = /(Z|[+-]\d{2}:\d{2})$/;
    var end = explicitZone.test(endText) ? Date.parse(endText) : NaN;
    var start = startText && explicitZone.test(startText) ? Date.parse(startText) : 0;
    if (!Number.isFinite(end) || !Number.isFinite(start) || (start && start >= end)) return;
    var fields = ['days','hours','minutes','seconds'].map(function(part) { return clock.querySelector('[data-event-' + part + ']'); });
    var status = clock.querySelector('[data-event-status]'), timer;
    function tick() {
      var now = Date.now(), upcoming = start > now;
      var remaining = Math.max(0, Math.ceil(((upcoming ? start : end) - now) / 1000));
      var parts = [Math.floor(remaining / 86400),Math.floor(remaining / 3600) % 24,Math.floor(remaining / 60) % 60,remaining % 60];
      fields.forEach(function(field,i) { if (field) field.textContent = String(parts[i]).padStart(2,'0'); });
      status.textContent = upcoming ? 'Comienza en' : remaining ? 'Finaliza en' : 'Evento finalizado';
      if (!remaining && timer) clearInterval(timer);
      return remaining > 0;
    }
    if (tick()) timer = setInterval(tick,1000);
  });
  document.querySelectorAll('[data-market-home-image]').forEach(function(image) {
    function useFallback() { if (image.dataset.fallbackUsed) return; image.dataset.fallbackUsed = 'true'; image.src = image.dataset.fallback; }
    image.addEventListener('error', useFallback);
    if (image.complete && !image.naturalWidth) useFallback();
  });
  if (!root) return;
  // Reservar únicamente la parte del header que está visible en pantalla.
  var stickyHeader=document.getElementById('tz-main-header');
  var headerFrame=0, headerAnimatingUntil=0, previousHeaderOffset=-1;
  var requestHeaderFrame=window.requestAnimationFrame || function(callback){return setTimeout(callback,16);};
  function updateHeaderOffset(){
    headerFrame=0;
    var bottom=stickyHeader ? stickyHeader.getBoundingClientRect().bottom : 0;
    var offset=Math.max(0,Math.min(window.innerHeight,Math.round(bottom)));
    if(offset!==previousHeaderOffset){
      root.style.setProperty('--market-header-height',offset+'px');previousHeaderOffset=offset;
      if(sidebarNav)updateSidebarAnchor();
      if(sections)scheduleCategoryHighlight();
    }
    if(performance.now()<headerAnimatingUntil) headerFrame=requestHeaderFrame(updateHeaderOffset);
  }
  function scheduleHeaderOffset(){if(!headerFrame)headerFrame=requestHeaderFrame(updateHeaderOffset);}
  updateHeaderOffset();
  window.addEventListener('scroll',scheduleHeaderOffset,{passive:true});
  window.addEventListener('resize',scheduleHeaderOffset,{passive:true});
  if(stickyHeader){
    new MutationObserver(function(){headerAnimatingUntil=performance.now()+450;scheduleHeaderOffset();}).observe(stickyHeader,{attributes:true,attributeFilter:['class']});
    if(window.ResizeObserver)new ResizeObserver(scheduleHeaderOffset).observe(stickyHeader);
    stickyHeader.addEventListener('transitionend',function(event){if(event.propertyName==='transform'){headerAnimatingUntil=0;scheduleHeaderOffset();}});
  }

  // Entrada sticky natural; al reaparecer la barra superior, conservar el
  // centro y los márgenes dentro del espacio realmente visible bajo el header.
  var sidebar=root.querySelector('.tz-market-sidebar-sticky');
  var sidebarNav=sidebar && sidebar.querySelector('.tz-market-side-nav');
  var sidebarHeader=stickyHeader && (stickyHeader.querySelector('.tz-nav-inner') || stickyHeader.querySelector('.tz-navbar-v2') || stickyHeader);
  var sidebarFrame=0;
  function updateSidebarAnchor(){
    sidebarFrame=0;
    if(!sidebarNav)return;
    var headerHeight=previousHeaderOffset>=0 ? previousHeaderOffset : 0;
    var available=Math.max(0,window.innerHeight-headerHeight-24);
    root.style.setProperty('--market-sidebar-height',available+'px');
    // Reservar espacio para toda la lista y limitar el margen superior a 12px.
    // Se actualiza en los mismos frames que la transición del header,
    // sin añadir otra animación que pueda retrasarlo y tapar el título.
    var panelHeight=sidebar.getBoundingClientRect().height;
    root.style.setProperty('--market-sidebar-top',headerHeight+Math.max(8,Math.min(12,(window.innerHeight-headerHeight-panelHeight)/2))+'px');
  }
  function scheduleSidebarAnchor(){if(!sidebarFrame)sidebarFrame=requestHeaderFrame(updateSidebarAnchor);}
  updateSidebarAnchor();
  function alignCatalogStart(){
    var layout=root.querySelector('.tz-market-layout');
    if(!layout || !sidebarNav)return;
    if(window.innerWidth<=760){root.style.removeProperty('--market-catalog-start-gap');return;}
    var documentTop=layout.getBoundingClientRect().top+(window.scrollY || 0);
    var anchor=parseFloat(root.style.getPropertyValue('--market-sidebar-top')) || 0;
    var firstTitle=sidebar.querySelector('.tz-rewards-side-title, .tz-rewards-side-link, .tz-market-side-label');
    var labelSpace=firstTitle?Math.max(0,firstTitle.getBoundingClientRect().top-sidebar.getBoundingClientRect().top):0;
    root.style.setProperty('--market-catalog-start-gap',(Math.max(0,anchor-documentTop)+labelSpace)+'px');
  }
  alignCatalogStart();
  window.addEventListener('resize',scheduleSidebarAnchor,{passive:true});
  window.addEventListener('resize',function(){requestHeaderFrame(alignCatalogStart);},{passive:true});
  if(sidebarNav && window.ResizeObserver){
    var sidebarObserver=new ResizeObserver(function(){scheduleSidebarAnchor();if((window.scrollY || 0)<=1)requestHeaderFrame(alignCatalogStart);});
    sidebarObserver.observe(sidebar);
    if(sidebarHeader)sidebarObserver.observe(sidebarHeader);
  }
  if(document.fonts && document.fonts.ready)document.fonts.ready.then(function(){updateSidebarAnchor();if((window.scrollY || 0)<=1)alignCatalogStart();});

  var login = root.querySelector('[data-market-login]');
  if (login) {
    var nickInput = login.querySelector('[data-market-nick]');
    var nameTag = root.querySelector('[data-market-player-name]');
    var bedrockInput = login.querySelector('[data-market-bedrock]');
    var prefix = login.querySelector('[data-market-login-prefix]');
    var loginMessage = login.querySelector('[data-market-login-message]');
    var platformValue = login.querySelector('[data-market-platform-value]');
    var platformStep = root.querySelector('[data-auth-platform-step]');
    var nickStep = root.querySelector('[data-auth-nick-step]');
    var authBack = root.querySelector('[data-auth-back]');
    var chosenPlatformButton = null;
    function isBedrock() {
      var selectedPlatform = platformValue || login.querySelector('input[name="market_platform"]:checked');
      return selectedPlatform && selectedPlatform.value === 'bedrock';
    }
    function cleanNick() { return nickInput.value.trim().replace(/^\.+/, ''); }
    function updateIdentity() {
      var bedrock = isBedrock(), nick = cleanNick();
      bedrockInput.value = bedrock ? '1' : '0';
      prefix.hidden = !bedrock;
      nickInput.maxLength = bedrock ? 32 : 16;
      nickInput.placeholder = bedrock ? 'Tu nick de Bedrock' : 'Tu nick de Minecraft';
      nickInput.setCustomValidity('');
      if (nameTag) nameTag.textContent = nick ? (bedrock ? '.' : '') + nick : 'Invitado';
      loginMessage.textContent = '';
    }
    if (platformStep && nickStep && platformValue) {
      platformStep.querySelectorAll('[data-auth-platform]').forEach(function(button) {
        button.addEventListener('click', function() {
          chosenPlatformButton = button;
          platformStep.querySelectorAll('[data-auth-platform]').forEach(function(option) { option.setAttribute('aria-pressed', option === button ? 'true' : 'false'); });
          platformValue.value = button.dataset.authPlatform;
          updateIdentity();
          platformStep.hidden = true; nickStep.hidden = false; nickInput.disabled = false;
          if (authBack) { authBack.setAttribute('aria-label','Volver a elegir plataforma'); authBack.title = 'Volver a elegir plataforma'; }
          nickInput.focus();
        });
      });
      if (authBack) authBack.addEventListener('click', function(event) {
        if (nickStep.hidden || event.button !== 0 || event.ctrlKey || event.metaKey || event.shiftKey || event.altKey) return;
        event.preventDefault();
        nickStep.hidden = true; platformStep.hidden = false; nickInput.disabled = true;
        nickInput.setCustomValidity(''); loginMessage.textContent = '';
        authBack.setAttribute('aria-label','Volver a categorías'); authBack.title = 'Volver a categorías';
        if (chosenPlatformButton) chosenPlatformButton.focus();
      });
    }
    nickInput.addEventListener('input', updateIdentity);
    login.querySelectorAll('input[name="market_platform"]').forEach(function (radio) { radio.addEventListener('change', updateIdentity); });
    login.addEventListener('submit', function (event) {
      if (nickStep && nickStep.hidden) { event.preventDefault(); return; }
      var nick = cleanNick(), bedrock = isBedrock();
      nickInput.setCustomValidity('');
      if (!nick || (!bedrock && !/^[A-Za-z0-9_]{3,16}$/.test(nick)) || (bedrock && (nick.length > 32 || /[\x00-\x1f\x7f]/.test(nick)))) {
        event.preventDefault();
        var message = bedrock ? 'Introduce tu nombre de Bedrock.' : 'Java: entre 3 y 16 letras, números o guiones bajos.';
        nickInput.setCustomValidity(message); loginMessage.textContent = message; nickInput.reportValidity(); return;
      }
      if (root.dataset.marketReturn) {
        try {
          var destination = new URL(root.dataset.marketReturn, location.origin);
          var returnMode = new URLSearchParams(location.search).get('catalog');
          if (['all','keys'].includes(returnMode)) destination.search = '?catalog=' + returnMode;
          if (destination.origin === location.origin && destination.pathname.startsWith('/category/')) sessionStorage.setItem('tz-market-login-return', JSON.stringify({path:destination.pathname + destination.search,created:Date.now()}));
        } catch (_) {}
      }
      // POST nativo a Tebex: la sesión solo se confirma tras su respuesta.
      nickInput.value = (bedrock ? '.' : '') + nick;
      bedrockInput.value = bedrock ? '1' : '0';
      if (nameTag) nameTag.textContent = nickInput.value;
    });
    updateIdentity();
  }
  var catalogMode = new URLSearchParams(location.search).get('catalog');
  var panel = root.querySelector('.tz-market-preview');
  var selected = null;
  function localURL(value, prefix) {
    var url = new URL(value, window.location.href);
    if (url.origin !== window.location.origin || !url.pathname.startsWith(prefix)) throw new Error('Ruta de tienda no válida.');
    return url;
  }
  function choose(card, userAction) {
    if (!panel || !card) return;
    if (selected) { selected.classList.remove('is-selected'); var oldLink = selected.querySelector('[data-market-select]'); if (oldLink) oldLink.removeAttribute('aria-current'); }
    selected = card; card.classList.add('is-selected');
    var link = card.querySelector('[data-market-select]'); if (link) link.setAttribute('aria-current', 'true');
    panel.querySelector('[data-market-preview-name]').textContent = card.dataset.marketName || 'Paquete';
    panel.querySelector('[data-market-preview-price]').textContent = card.dataset.marketPrice || '';
    var image = panel.querySelector('[data-market-preview-image]'); image.hidden = false; image.src = card.dataset.marketImage; image.alt = 'Imagen de ' + card.dataset.marketName;
    var detail = panel.querySelector('[data-market-detail]');
    try {
      var remote = card.dataset.marketRemote === 'true';
      detail.href = localURL(card.dataset.marketAction, remote ? '/package/' : '/tier/quote').href;
      detail.classList.toggle('triplezone__toogle--modal', remote);
      if (remote) detail.dataset.remote = detail.href; else detail.removeAttribute('data-remote');
      detail.setAttribute('aria-label', (remote ? 'Ver ' : 'Ver cambio a ') + card.dataset.marketName); detail.hidden = false;
    } catch (_) { detail.hidden = true; }
    panel.querySelector('[data-market-preview-status]').textContent = userAction ? 'Vista previa de ' + card.dataset.marketName : '';
    panel.setAttribute('aria-busy', 'false');
  }
  function selectInitial() {
    var cards = Array.from(root.querySelectorAll('[data-market-product]'));
    var pinned = root.dataset.marketOfferId;
    var featured = (pinned && cards.find(function(card) { return card.dataset.marketProduct === pinned; })) || cards.find(function(card) { return card.dataset.marketDiscount === 'true'; }) || cards[0];
    if (featured && featured !== selected) choose(featured, false);
  }
  root.addEventListener('click', function (event) {
    if (event.defaultPrevented || event.button !== 0 || event.ctrlKey || event.metaKey || event.shiftKey || event.altKey || !(event.target instanceof Element)) return;
    var jump = event.target.closest('[data-market-jump]');
    if (jump) {
      var target = document.getElementById(jump.dataset.marketJump);
      if (target) {
        event.preventDefault();
        if (target.dataset.marketLoadState === 'failed') target.dataset.marketLoadState='';
        navigateSection(target,true);
        history.replaceState(null,'','#'+target.id);
        markActiveCategory(target.id);
      }
    }
  });
  var player = root.querySelector('[data-market-player]');
  if (player) {
    function fallback() { if (player.dataset.fallbackUsed) return; player.dataset.fallbackUsed = 'true'; player.src = player.dataset.fallback; }
    player.addEventListener('error', fallback);
    if (player.complete && !player.naturalWidth) fallback();
  }
  var queue = [], active = 0;
  function showFailure(section, text) {
    var slot = section.querySelector('[data-market-section-content]');
    var message = document.createElement('div'); message.className = 'tz-market-load-error'; message.dataset.marketLoadError=''; message.setAttribute('role', 'status');
    var p = document.createElement('p'); p.textContent = text; message.appendChild(p);
    var retry = document.createElement('button'); retry.type = 'button'; retry.textContent = 'Volver a cargar'; retry.addEventListener('click', function () { if(root.thunderResetCatalog)root.thunderResetCatalog();root.querySelectorAll('[data-market-load-state="failed"]').forEach(function(failed){failed.dataset.marketLoadState='';enqueue(failed);}); }); message.appendChild(retry);
    slot.replaceChildren(message); slot.setAttribute('aria-busy','false');
  }
  async function load(section) {
    var slot=section.querySelector('[data-market-section-content]');if(!slot)return;
    section.dataset.marketLoadState='loading';slot.setAttribute('aria-busy','true');
    try{
      if(typeof root.thunderLoadCatalog!=='function')throw new Error('Falta instalar thunder-market-api.js en la plantilla.');
      var catalog=await root.thunderLoadCatalog(section);
      slot.replaceChildren(catalog);slot.setAttribute('aria-busy','false');section.dataset.marketLoadState='ready';selectInitial();
      document.dispatchEvent(new CustomEvent('thunder:catalog-updated',{detail:{root:slot}}));
    }catch(error){section.dataset.marketLoadState='failed';showFailure(section,error.name==='AbortError'?'Tebex está tardando en responder. Puedes volver a intentarlo.':error.message);}
    finally{finishNavigation();scheduleCategoryHighlight();}
  }
  function pump() {
    while (active < 2 && queue.length) {
      var section = queue.shift(); active++;
      load(section).finally(function () { active--; pump(); });
    }
  }
  function enqueue(section) {
    if (!section || section.dataset.marketLoadState) return;
    section.dataset.marketLoadState = 'queued'; queue.push(section); pump();
  }
  selectInitial();
  var sections = Array.from(root.querySelectorAll('[data-market-section]'));
  // Marcar la sección que ocupa la zona superior de lectura al hacer scroll.
  var categoryLinks=Array.from(root.querySelectorAll('[data-market-jump]'));
  var categoryList=root.querySelector('.tz-market-side-list');
  var categoryHighlightFrame=0, highlightedCategory;
  function markActiveCategory(id){
    if(highlightedCategory===id)return;
    highlightedCategory=id;
    var currentLink=null;
    categoryLinks.forEach(function(link){
      if(link.dataset.marketJump===id){link.setAttribute('aria-current','true');currentLink=link;}
      else link.removeAttribute('aria-current');
    });
    if(categoryList)categoryList.querySelectorAll('.tz-market-nav-group').forEach(function(group){
      var parent=group.querySelector(':scope > [data-market-jump]');
      if(parent)parent.classList.toggle('is-active-parent',!!currentLink && group.contains(currentLink));
    });
    // Al estar plegada, mantener visible la categoría padre de la selección.
    if(currentLink && !currentLink.getClientRects().length){var group=currentLink.closest('.tz-market-nav-group');if(group)currentLink=group.querySelector(':scope > [data-market-jump]');}
    // Mover solo la lista interna, sin desplazar la página al seleccionar.
    if(currentLink && categoryList && categoryList.contains(currentLink) && categoryList.clientHeight>0 && categoryList.scrollHeight>categoryList.clientHeight){
      var listBox=categoryList.getBoundingClientRect(),linkBox=currentLink.getBoundingClientRect();
      if(linkBox.top<listBox.top)categoryList.scrollTop+=linkBox.top-listBox.top;
      else if(linkBox.bottom>listBox.bottom)categoryList.scrollTop+=linkBox.bottom-listBox.bottom;
    }
  }
  function updateCategoryHighlight(){
    categoryHighlightFrame=0;
    var top=Math.max(0,previousHeaderOffset);
    var readingLine=top+Math.min(180,Math.max(1,(window.innerHeight-top)*.25));
    var visible=[];
    sections.forEach(function(section){
      var box=section.getBoundingClientRect();
      if(box.bottom>top && box.top<window.innerHeight)visible.push({section:section,top:box.top});
    });
    // Antes de alcanzar la primera categoría, el visitante está en Gasta y gana.
    // No anticipar la selección de Halloween aunque su banner asome por abajo.
    var firstSection=sections[0];
    if(firstSection && firstSection.getBoundingClientRect().top>readingLine){markActiveCategory(null);return;}
    if(!visible.length){markActiveCategory(null);return;}
    var current=visible[0].section;
    visible.forEach(function(item){if(item.top<=readingLine)current=item.section;});
    markActiveCategory(current.id);
  }
  function scheduleCategoryHighlight(){
    if(!categoryHighlightFrame)categoryHighlightFrame=requestHeaderFrame(updateCategoryHighlight);
  }
  window.addEventListener('scroll',scheduleCategoryHighlight,{passive:true});
  window.addEventListener('resize',scheduleCategoryHighlight,{passive:true});
  if(window.ResizeObserver){
    var catalogForHighlight=root.querySelector('.tz-market-catalog');
    if(catalogForHighlight)new ResizeObserver(scheduleCategoryHighlight).observe(catalogForHighlight);
  }
  scheduleCategoryHighlight();

  var pendingNavigation = null;
  function finishNavigation() {
    if (!pendingNavigation) return;
    var pending=pendingNavigation;
    if (!pending.before.every(function(section){return ['ready','failed'].includes(section.dataset.marketLoadState);})) return;
    pendingNavigation=null;
    if (typeof pending.target.scrollIntoView==='function') pending.target.scrollIntoView({behavior:pending.smooth && !window.matchMedia('(prefers-reduced-motion:reduce)').matches ? 'smooth' : 'auto',block:'start'});
  }
  function navigateSection(target,smooth) {
    var index=sections.indexOf(target);if(index<0)return;
    // La navegación solo espera su destino, nunca todas las categorías anteriores.
    pendingNavigation={target:target,before:[target],smooth:smooth};
    if (target.dataset.marketLoadState==='queued') {
      queue=queue.filter(function(section){return section!==target;});queue.unshift(target);
    }
    if (!target.dataset.marketLoadState) {
      target.dataset.marketLoadState='queued';queue.unshift(target);pump();
    }
    finishNavigation();
  }
  // La interacción manual del visitante tiene prioridad sobre el salto pendiente.
  ['wheel','touchstart','keydown'].forEach(function(type){window.addEventListener(type,function(){pendingNavigation=null;},{passive:true});});
  window.addEventListener('hashchange',function(){
    var target=document.getElementById(location.hash.slice(1));
    if(target && sections.includes(target)){
      if(target.dataset.marketLoadState==='failed')target.dataset.marketLoadState='';
      navigateSection(target,true);
    }
  });
  var initialId=location.hash.slice(1);
  if(!initialId && catalogMode!=='all') initialId='market-category-'+root.dataset.marketCurrentCategory;
  var initialTarget=document.getElementById(initialId);
  if(initialTarget && sections.includes(initialTarget)) navigateSection(initialTarget,false);
  if (root.hasAttribute('data-market-unified')) sections.forEach(enqueue);
  else if ('IntersectionObserver' in window) {
    var observer = new IntersectionObserver(function (entries) { entries.forEach(function (entry) { if (entry.isIntersecting) { enqueue(entry.target); observer.unobserve(entry.target); } }); },{rootMargin:'200px 0px'});
    sections.forEach(function (section) { observer.observe(section); });
  } else sections.forEach(enqueue);
  }
  var apiRoot=document.querySelector('[data-market-public-token]');
  if(window.thunderEnsureCatalogHeading)window.thunderEnsureCatalogHeading(apiRoot || document.querySelector('[data-market-root]'));
  if(apiRoot && typeof apiRoot.thunderPrepareCatalog==='function'){
    function start(){
      var catalog=apiRoot.querySelector('.tz-market-catalog');
      if(catalog)catalog.setAttribute('aria-busy','true');
      apiRoot.thunderPrepareCatalog().then(function(){
        if(catalog)catalog.setAttribute('aria-busy','false');initialize();
      }).catch(function(error){
        if(!catalog)return;
        catalog.setAttribute('aria-busy','false');
        var message=document.createElement('div');message.className='tz-market-load-error';message.setAttribute('role','status');
        var text=document.createElement('p');text.textContent=error.name==='AbortError'?'Tebex está tardando en responder. Puedes volver a intentarlo.':error.message;
        var retry=document.createElement('button');retry.type='button';retry.textContent='Volver a cargar';retry.addEventListener('click',function(){retry.disabled=true;apiRoot.thunderResetCatalog();start();});
        message.appendChild(text);message.appendChild(retry);catalog.replaceChildren(message);
      });
    }
    start();
  }else initialize();
})();
