/* Catálogo público oficial: una petición para todas las categorías y sus paquetes. */
(function(){
  'use strict';
  var root=document.querySelector('[data-market-public-token]');
  if(!root)return;
  var catalogRewardsBanner=root.querySelector('[data-thunder-rewards-context][data-rewards-layout="banner"]'),catalogRecentPurchases=root.querySelector('[data-market-recent-purchases]');
  // Identificador público: la configuración permanece en el controlador del catálogo.
  if(!root.dataset.marketPublicToken)root.dataset.marketPublicToken='p42r-a6e3b70e3dd621852bacd1346cd7aa605232ca82';
  var pending=null,aliases=new Map(),legacySections=Array.from(root.querySelectorAll('[data-market-section]'));
  // Extras comerciales: solo información derivada del catálogo, nunca precios de cobro.
  // Recompensas y upsells de carrito requieren integración de servidor y permanecen inactivos.
  var commerce={unitPrices:true,volumeSavings:true,bestValue:true,contentLinks:true,billingLabels:true,analyticsEnabled:false};
  root.thunderCommerceConfig=commerce;
  var pricing=new Map();
  var legacyTemplate=root.querySelector('[data-market-legacy-categories]');
  if(legacyTemplate)legacySections=legacySections.concat(Array.from(legacyTemplate.content.querySelectorAll('[data-market-section]')));
  root.dataset.marketApiVersion='20261122-canonical';
  function element(tag,className,text){var node=document.createElement(tag);if(className)node.className=className;if(text!==undefined)node.textContent=text;return node;}
  function imageURL(value){
    if(value && typeof value==='object')value=value.url;
    try{var u=new URL(value || root.dataset.marketFallbackImage,location.origin);if(u.protocol==='https:' || u.origin===location.origin)return u.href;}catch(_){}
    return root.dataset.marketFallbackImage;
  }
  function money(p){
    if(p.custom_price || p.customPrice)return 'Elige el importe';
    var price=p.total_price;
    if(price===undefined || price===null || (typeof price==='string' && !price.trim()) || !Number.isFinite(Number(price)) || Number(price)<0)return 'Consultar';
    if(Number(price)===0)return 'Gratis';
    var currency=typeof p.currency==='string'?p.currency:'USD';
    try{return new Intl.NumberFormat('en-US',{style:'currency',currency:currency,currencyDisplay:'narrowSymbol'}).format(Number(price));}catch(_){return Number(price).toFixed(2)+' '+currency;}
  }
  function commercialQuantity(p){
    var match=String(p.name || '').trim().match(/^(?:([x×])\s*)?(\d+(?:[.,]\d{3})*)\s+(.+)$/i);
    if(!match || (!match[1] && !/^zafiros?$/i.test(match[3].trim())))return null;
    var count=Number(match[2].replace(/[.,]/g,'')),family=match[3].trim().replace(/\s+/g,' ');
    if(!Number.isSafeInteger(count) || count<=0)return null;
    return {count:count,family:family,key:family.normalize('NFKC').toLowerCase()};
  }
  function exactPrice(p){
    if(p.type!=='single' || p.has_options || p.custom_price || p.customPrice || p.disabled===true || p.active===false)return null;
    var currency=String(p.currency || '').toUpperCase();
    if(!/^[A-Z]{3}$/.test(currency) || p.total_price===null || p.total_price===undefined)return null;
    try{
      var digits=new Intl.NumberFormat('en-US',{style:'currency',currency:currency}).resolvedOptions().maximumFractionDigits;
      var match=String(p.total_price).match(/^(\d+)(?:\.(\d+))?$/);
      if(!match || !Number.isSafeInteger(Number(match[1])))return null;
      var fraction=(match[2] || '').replace(/0+$/,'');
      // Si la API devuelve una precisión inesperada, no inventar redondeos comerciales.
      if(fraction.length>digits)return null;
      var minor=BigInt(match[1])*BigInt(10**digits)+BigInt(fraction.padEnd(digits,'0') || '0');
      if(minor<=0n || minor>BigInt(Number.MAX_SAFE_INTEGER))return null;
      return {minor:minor,currency:currency,digits:digits};
    }catch(_){return null;}
  }
  function pricingKey(p,category){return String(category.id)+'|'+String(p.id);}
  function preparePricing(products,category){
    var families=new Map();
    products.forEach(function(p){
      var quantity=commercialQuantity(p),price=exactPrice(p);
      if(!quantity || !price)return;
      // No promover llaves Halloween hasta validar su contenido y comercialización.
      if(/llave|key/i.test(quantity.family) && /hallow|evento/i.test(category.name+' '+quantity.family))return;
      var key=quantity.key+'|'+price.currency;
      var info={quantity:quantity,price:price,saving:0,best:false,baseCount:quantity.count};
      pricing.set(pricingKey(p,category),info);
      if(!families.has(key))families.set(key,[]);
      families.get(key).push(info);
    });
    families.forEach(function(values){
      values.sort(function(a,b){return a.quantity.count-b.quantity.count;});
      if(values.length<2 || new Set(values.map(function(v){return v.quantity.count;})).size!==values.length)return;
      var base=values[0],best=base;
      values.forEach(function(info){
        var reference=base.price.minor*BigInt(info.quantity.count);
        var actual=info.price.minor*BigInt(base.quantity.count);
        info.baseCount=base.quantity.count;
        // Enteros en unidades monetarias menores; porcentaje truncado para no exagerar el ahorro.
        if(actual<reference)info.saving=Number((reference-actual)*100n/reference);
        if(info.price.minor*BigInt(best.quantity.count)<best.price.minor*BigInt(info.quantity.count))best=info;
      });
      if(best.saving>0)best.best=true;
    });
  }
  function addCommercialInfo(article,p,category){
    var copy=article.querySelector('.tz-market-card-copy'),info=pricing.get(pricingKey(p,category));
    var extra=element('div','tz-market-product-extras');
    if(info && commerce.unitPrices){
      var unit=/esencias?/i.test(info.quantity.family)?'esencia':/zafiros?/i.test(info.quantity.family)?'zafiro':/llaves?/i.test(info.quantity.family)?'llave':'unidad';
      var value=Number(info.price.minor)/(10**info.price.digits)/info.quantity.count;
      var precision=value<0.01?6:Math.min(6,info.price.digits+2);
      var formatter=new Intl.NumberFormat('en-US',{style:'currency',currency:info.price.currency,currencyDisplay:'narrowSymbol',minimumFractionDigits:info.price.digits,maximumFractionDigits:precision});
      var display=Number(value.toFixed(precision))===0?'< '+formatter.format(10**(-precision)):formatter.format(value);
      extra.appendChild(element('span','tz-market-unit-price',(display.startsWith('<')?'':'≈ ')+display+' / '+unit));
    }
    if(info && info.saving>0 && commerce.volumeSavings){
      var saving=element('span','tz-market-volume-saving','Ahorras '+info.saving+' % por unidad');
      saving.title='Comparado con el precio por unidad del paquete x'+info.baseCount+' de esta categoría y moneda.';
      extra.appendChild(saving);
      if(info.best && commerce.bestValue){
        var badge=element('span','tz-market-value-badge','Mayor ahorro');
        badge.title=saving.title;article.querySelector('.tz-market-card-art').appendChild(badge);
      }
    }
    if(commerce.billingLabels && (p.type==='subscription' || p.type==='both'))extra.appendChild(element('span','tz-market-billing-note',p.type==='subscription'?'Suscripción · revisa las condiciones':'Compra única o suscripción'));
    if(commerce.contentLinks){
      var details=productLink(p,'tz-market-content-link');details.textContent='Ver contenido';details.setAttribute('aria-label','Ver contenido y condiciones de '+p.name);article.querySelector('.tz-market-card-art').appendChild(details);
    }
    if(extra.children.length)copy.appendChild(extra);
  }
  function recordSelection(p,category){
    // Integración optativa, sin cookies, nicks ni envío a terceros. No equivale a una compra.
    if(!commerce.analyticsEnabled)return;
    document.dispatchEvent(new CustomEvent('thunder:commerce',{detail:{event:'select_package',item_id:String(p.id),item_name:p.name,category:category.name,price:p.total_price,currency:p.currency}}));
  }
  function productLink(p,className){
    var link=element('a',(className?className+' ':'')+'triplezone__toogle--modal');
    // Tebex vuelve a validar contenido, precio, identidad y disponibilidad en la ficha/checkout.
    link.href='/package/'+encodeURIComponent(String(p.identifier || p.id));
    link.dataset.remote=link.getAttribute('href');link.dataset.marketSelect='';link.setAttribute('aria-label','Ver '+p.name);return link;
  }
  function registry(){
    var template=root.querySelector('[data-market-pet-registry]'),map=new Map();
    if(template)template.content.querySelectorAll('[data-package-name]').forEach(function(node){map.set(node.dataset.packageName,node.dataset.petId);});
    return {map:map,base:template?template.dataset.petBase:''};
  }
  var pets=registry();
  function card(p,category,isBanner){
    var article=element('article','tz-market-card'+(isBanner?' tz-market-card--banner':'')),price=money(p),image=imageURL(p.image);
    if(isBanner)article.dataset.marketBanner='true';
    article.dataset.marketProduct=String(p.id);article.dataset.marketName=p.name;
    article.dataset.marketImage=image;article.dataset.marketPrice=price;article.dataset.marketCategory=category.name;
    article.dataset.marketPriceRaw=p.custom_price || p.customPrice?'':String(p.total_price===undefined || p.total_price===null?'':p.total_price);
    article.dataset.marketCurrency=p.currency || 'USD';article.dataset.marketDisableQuantity=String(!!p.disable_quantity);
    article.dataset.marketAction='/package/'+encodeURIComponent(String(p.identifier || p.id));article.dataset.marketRemote='true';
    article.dataset.marketDiscount=Number(p.discount)>0?'true':'false';
    article.dataset.marketBilling=p.type==='subscription'?'Suscripción · consulta las condiciones':p.type==='both'?'Compra única o suscripción':'Compra única';
    var pet=pets.map.get(p.name),hasPet=pet && pets.base;
    var shell=element('div','tz-market-select');
    var art=element('div','tz-market-card-art'+(hasPet?' tz-market-pet-art':''));
    if(isBanner)art.appendChild(element('span','tz-market-card-pack-label','PACK'));
    if(Number(p.discount)>0)art.appendChild(element('span','tz-market-card-sale','OFERTA'));
    var img=element('img');img.src=image;img.alt=hasPet?p.name:'';img.width=360;img.height=300;img.loading='eager';img.decoding='async';
    if(hasPet){
      var media=element('div','tz-market-pet-media');media.dataset.petMedia='';media.dataset.petCatalog='';media.dataset.petId=pet;media.dataset.petBase=pets.base;
      if(pet==='mini_guerrero')media.dataset.petSkin=root.dataset.marketSkin || '';
      var fallback=element('div');fallback.dataset.petFallback='';var fallbackLink=productLink(p);fallbackLink.appendChild(img);fallback.appendChild(fallbackLink);media.appendChild(fallback);
      var frame=element('iframe');frame.dataset.petFrame='';frame.title='Vista interactiva de '+p.name;frame.hidden=true;frame.loading='lazy';frame.setAttribute('allowtransparency','true');frame.setAttribute('sandbox','allow-scripts allow-same-origin');frame.referrerPolicy='strict-origin-when-cross-origin';frame.style.cssText='background:transparent!important;color-scheme:normal';media.appendChild(frame);
      var toggle=element('button','tz-market-pet-toggle','Ver 3D');toggle.type='button';toggle.dataset.petToggle='';toggle.hidden=true;media.appendChild(toggle);art.appendChild(media);
    }else{var artLink=productLink(p,'tz-market-art-link');artLink.appendChild(img);art.appendChild(artLink);}
    var type=p.type==='subscription'?'subscribe':'single',addURL='/checkout/packages/add/'+encodeURIComponent(String(p.id))+'/'+type;
    var cart=element('button','tz-market-quick-cart');cart.type='button';cart.setAttribute('aria-label','Añadir '+p.name+' al carrito');cart.title='Añadir al carrito';cart.innerHTML='<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M3 4h2l2.4 11h10.9l2.1-8H5.7"/><circle cx="9" cy="19" r="1.25"/><circle cx="17" cy="19" r="1.25"/></svg>';
    cart.classList.add('tz-btn-add-cart');cart.dataset.addUrl=addURL;
    if(p.has_options || p.custom_price || p.customPrice)cart.dataset.nativeOptions='true';
    var buy=element('a','tz-market-buy tz-market-price-buy','Comprar');buy.href=addURL;buy.setAttribute('aria-label','Comprar '+p.name+' por '+price);
    shell.appendChild(art);shell.appendChild(cart);
    var copy=element('div','tz-market-card-copy'),titleLink=productLink(p,'tz-market-title-link');titleLink.appendChild(element('h3','',p.name));copy.appendChild(titleLink);var priceNode=element('div','tz-market-card-price');priceNode.appendChild(element('strong','',price));var priceSlot=element('div','tz-market-price-slot');priceSlot.appendChild(priceNode);var priceActions=element('div','tz-market-price-actions');priceActions.appendChild(buy);
    priceSlot.appendChild(priceActions);copy.appendChild(priceSlot);shell.appendChild(copy);article.appendChild(shell);
    addCommercialInfo(article,p,category);
    return article;
  }
  function flatten(values){
    var nodes=new Map(),seen=new Set();
    function visit(list,parent){list.forEach(function(c){
      if(!c || c.id===undefined || seen.has(c))return;seen.add(c);
      var id=String(c.id),node=Object.assign({},c),previous=nodes.get(id);
      if(!node.parent && parent)node.parent={id:parent};
      if(previous){node=Object.assign({},previous,node);if(Array.isArray(previous.packages) && (!Array.isArray(node.packages) || previous.packages.length>node.packages.length))node.packages=previous.packages;}
      nodes.set(id,node);if(Array.isArray(c.subcategories))visit(c.subcategories,id);
    });}
    visit(values,null);
    Array.from(nodes.values()).forEach(function(c){var parent=c.parent;if(parent && typeof parent==='object' && parent.id!==undefined && !nodes.has(String(parent.id)))nodes.set(String(parent.id),Object.assign({packages:[]},parent));});
    return Array.from(nodes.values());
  }
  function parentId(category){var p=category.parent;return p && typeof p==='object'?String(p.id || ''):p?String(p):'';}
  function ordered(values){return values.slice().sort(function(a,b){var x=Number(a.order),y=Number(b.order);return Number.isFinite(x) && Number.isFinite(y)?x-y:0;});}
  var catalogChildren=new Map(),catalogThemes=new Map(),catalogIcons=new Map();
  function configureHierarchy(all){
    catalogChildren.clear();catalogThemes.clear();
    all.forEach(function(c){var parent=parentId(c);if(!all.has(parent) || parent===String(c.id))parent='';if(!catalogChildren.has(parent))catalogChildren.set(parent,[]);catalogChildren.get(parent).push(c);});
    catalogChildren.forEach(function(list,key){catalogChildren.set(key,ordered(list));});
    if(!catalogChildren.has(''))catalogChildren.set('',[]);
    var visited=new Set();
    function theme(c,inherited){var id=String(c.id);if(visited.has(id))return;visited.add(id);var value=eventCategory(c)?'halloween':inherited;catalogThemes.set(id,value);(catalogChildren.get(id)||[]).forEach(function(child){theme(child,value);});}
    (catalogChildren.get('')||[]).forEach(function(c){theme(c,'');});
    // Una relación inválida no puede ocultar categorías ni provocar recursión infinita.
    all.forEach(function(c){if(!visited.has(String(c.id))){catalogChildren.get('').push(c);theme(c,'');}});
  }
  function configuredCategoryImage(value){
    if(value && typeof value==='object')value=value.url || value.src;
    if(typeof value!=='string')return '';value=value.trim();
    if(!value || /^(?:0|false|null|none|undefined|array|\[object object\])$/i.test(value))return '';
    try{var url=new URL(value,location.origin);return url.protocol==='https:' || url.origin===location.origin?url.href:'';}catch(_){return '';}
  }
  function categoryImage(category,all){
    var direct=configuredCategoryImage(category.image_url) || configuredCategoryImage(category.image);if(direct)return direct;
    var menu=legacySections.find(function(section){var matched=matchLegacy(section,all);return configuredCategoryImage(section.dataset.marketCategoryImage) && matched && String(matched.id)===String(category.id);});
    return menu?configuredCategoryImage(menu.dataset.marketCategoryImage):'';
  }
  function sectionBody(category,all,seen){
    var content=element('div','tz-market-section-content');content.dataset.marketSectionContent='';content.setAttribute('aria-busy','false');
    var children=catalogChildren.get(String(category.id)) || [];
    if((category.packages || []).length || !children.length)content.appendChild(renderCategory(category,catalogThemes.get(String(category.id))));
    children.forEach(function(child){if(!seen.has(String(child.id)))content.appendChild(categorySection(child,all,seen,true));});return content;
  }
  function categoryLabel(category){
    var raw=/^mascotas$/i.test(String(category.name).trim())?'Miniaturas':String(category.name || '').trim();
    if(!raw)return '';
    var lower=raw.toLowerCase();
    return lower.charAt(0).toUpperCase()+lower.slice(1);
  }
  function categorySubtitle(category){
    var kind=iconKind(category);
    if(kind==='temporada')return 'Recompensas exclusivas cada temporada.';
    if(kind==='rangos')return 'Ventajas únicas y kits exclusivos.';
    if(kind==='zafiros')return 'Moneda premium con hasta +20 % extra.';
    return 'Mejora tu experiencia en ThunderMC.';
  }
  function categorySection(category,all,seen,sub){
    var key=String(category.id),id='market-category-'+key;seen.add(key);
    var section=element('section',sub?'tz-market-subsection':'tz-market-section tz-market-category-stage');section.id=id;section.dataset.marketSection='';section.dataset.marketCategoryId=key;section.dataset.marketLoadState='ready';if(sub)section.dataset.marketParent=parentId(category);section.setAttribute('aria-labelledby',id+'-title');
    var heading=element('header',sub?'tz-market-subcategory-heading':'tz-market-section-heading tz-market-category-title-only'),title=element(sub?'h3':'h2','',categoryLabel(category));title.id=id+'-title';heading.appendChild(title);
    if(!sub)heading.appendChild(element('p','tz-market-category-subtitle',categorySubtitle(category)));
    section.append(heading,sectionBody(category,all,seen));return section;
  }
  // Mostrar únicamente RANGOS, ZAFIROS y PASE DE BATALLA (más sus subcategorías).
  function publicCategories(values){
    var raw=new Map(flatten(values).map(function(c){return [String(c.id),c];})),allowed=new Set(),all=new Map();
    function matchRoot(c){
      var n=normal(c.name),s=normal(c.slug);
      if(n.indexOf('pasedebatalla')!==-1 || s.indexOf('pasedebatalla')!==-1 || n==='battlepass')return 1;
      if(String(c.id)==='3350986' || n==='rangos' || s==='rangos')return 2;
      if(n.indexOf('zafiro')!==-1 || s.indexOf('zafiro')!==-1)return 3;
      return 0;
    }
    raw.forEach(function(c,id){if(matchRoot(c))allowed.add(id);});
    var changed=true;
    while(changed){changed=false;raw.forEach(function(c,id){if(!allowed.has(id) && allowed.has(parentId(c))){allowed.add(id);changed=true;}});}
    allowed.forEach(function(id){var c=raw.get(id);all.set(id,c);});
    var hasRangos=false,hasZafiros=false,hasPase=false;
    all.forEach(function(c){
      var kind=matchRoot(c);
      if(kind===1){hasPase=true;c.order=1;}
      else if(kind===2){hasRangos=true;c.order=2;}
      else if(kind===3){hasZafiros=true;c.order=3;}
    });
    if(!hasPase)all.set('thunder-pase-batalla',{id:'thunder-pase-batalla',name:'PASE DE BATALLA',slug:'pase-de-batalla',packages:[],order:1});
    if(!hasRangos)all.set('thunder-rangos',{id:'thunder-rangos',name:'RANGOS',slug:'rangos',packages:[],order:2});
    if(!hasZafiros)all.set('thunder-zafiros',{id:'thunder-zafiros',name:'ZAFIROS',slug:'zafiros',packages:[],order:3});
    return all;
  }
  async function categories(){
    if(pending)return pending;
    pending=(async function(){
      var token=root.dataset.marketPublicToken;
      if(!/^[A-Za-z0-9-]+$/.test(token))throw new Error('Falta configurar el token público del catálogo.');
      var cacheKey='thunder-public-catalog-v1:'+token,preview=new URLSearchParams(location.search).has('preview');
      if(!preview){try{var cached=JSON.parse(sessionStorage.getItem(cacheKey) || 'null');if(cached && Date.now()-cached.at>=0 && Date.now()-cached.at<45000 && Array.isArray(cached.data))return publicCategories(cached.data);}catch(_){} }
      var controller=new AbortController(),timer=setTimeout(function(){controller.abort();},15000);
      try{
        var response=await fetch('https://headless.tebex.io/api/accounts/'+encodeURIComponent(token)+'/categories?includePackages=1',{credentials:'omit',signal:controller.signal,headers:{Accept:'application/json'}});
        if(!response.ok)throw new Error('Tebex no ha respondido al catálogo (HTTP '+response.status+').');
        var body=await response.json();if(!body || !Array.isArray(body.data))throw new Error('La respuesta del catálogo no es válida.');
        if(!preview){try{sessionStorage.setItem(cacheKey,JSON.stringify({at:Date.now(),data:body.data}));}catch(_){} }
        return publicCategories(body.data);
      }finally{clearTimeout(timer);}
    })();return pending;
  }
  root.thunderResetCatalog=function(){pending=null;try{sessionStorage.removeItem('thunder-public-catalog-v1:'+root.dataset.marketPublicToken);}catch(_){} };
  // DATOS DE EJEMPLO: se sustituyen automáticamente al existir LITE / MVP en Tebex.
  // Las tarjetas de ejemplo no tienen ID ni enlaces de compra.
  var rankProfiles=[
    {key:'lite',name:'LITE',price:4.99,features:['Comandos de utilidad','Personalización del chat','Kit de bienvenida','Acceso prioritario']},
    {key:'vip',name:'VIP',price:9.99,features:['Ventajas del rango LITE','Más hogares disponibles','Colores y tags exclusivos','Bonificaciones en el juego']},
    {key:'mvp',name:'MVP',price:24.99,features:['Ventajas del rango VIP','Más opciones de personalización','Kit MVP exclusivo','Cosméticos exclusivos']}
  ];
  function rankKey(value){var key=String(value || '').toUpperCase().replace(/^RANGO\s+/,'').replace(/\b(?:MENSUAL|MONTHLY|PERMANENTE|PERMANENT|LIFETIME)\b/g,'').replace(/[()[\]–—:_-]/g,'').replace(/\s+/g,'');return key==='LITE'?'lite':key==='VIP'?'vip':key==='MVP'?'mvp':'';}
  function rankFeatures(product){
    var template=document.createElement('template');template.innerHTML=String(product.description || '');
    template.content.querySelectorAll('script,style,iframe,object,form,noscript').forEach(function(n){n.remove();});
    var rows=Array.from(template.content.querySelectorAll('li,[data-rank-feature]'));
    if(!rows.length)rows=Array.from(template.content.querySelectorAll('div')).filter(function(n){return n.firstElementChild && /^(SPAN|STRONG|B)$/.test(n.firstElementChild.tagName) && Array.from(n.children).some(function(c){return c.tagName==='BR';});}).map(function(n){return n.firstElementChild;});
    var seen=new Set();return rows.map(function(n){return n.textContent.replace(/\s+/g,' ').trim().replace(/^[•·✓✔☑\s]+/,'');}).filter(function(text){if(!text || text.length>160 || seen.has(text))return false;seen.add(text);return true;}).slice(0,6);
  }
  function rankPeriod(product){
    if(product.type==='both')return {short:'',label:'Compra única o suscripción'};
    if(product.type!=='subscription')return {short:'',label:'Compra única'};
    var period=product.expiry_period,n=period && Number(period.count),units={day:['día','días'],week:['semana','semanas'],month:['mes','meses'],year:['año','años']};
    if(!period || !Number.isSafeInteger(n) || n<1 || !units[period.unit])return {short:'',label:'Suscripción'};
    var term=(n===1?'':n+' ')+units[period.unit][n===1?0:1];return {short:' / '+term,label:'Suscripción · cada '+term};
  }
  function rankEmblem(profile){
    var mark=element('span','tz-rank-symbol');mark.setAttribute('aria-hidden','true');
    var symbol=profile.key==='lite'?'<path d="m40 16 19 23-19 25-19-25Z"/><path d="m21 39 19 5 19-5M40 16v48"/>':profile.key==='vip'?'<path d="m15 30 13 9 12-20 12 20 13-9-7 29H22Z"/><path d="M25 65h30"/>':'<path d="m40 13 24 10v22c0 13-24 24-24 24S16 58 16 45V23Z"/><path d="m43 25-15 21h12l-3 13 16-22H41Z"/>';
    mark.innerHTML='<svg viewBox="0 0 80 80" fill="none" stroke="currentColor" stroke-width="2.5" stroke-linejoin="round"><path d="m40 4 30 17v35L40 76 10 56V21Z" fill="currentColor" fill-opacity=".08" stroke-opacity=".3"/>'+symbol+'</svg>';return mark;
  }
  function rankPlan(profile,product,category,currency,billingMode,variants){
    billingMode=billingMode || 'monthly';variants=variants || {};var unavailablePermanent=!product && billingMode==='permanent';
    var demo=!product,article=demo?element('article','tz-market-card'):card(product,category,false),buy,cart;
    if(!demo){buy=article.querySelector('.tz-market-buy');cart=article.querySelector('.tz-market-quick-cart');}
    article.replaceChildren();article.classList.add('tz-rank-plan','tz-rank-plan--'+profile.key);article.dataset.rankTier=profile.key;article.dataset.rankBillingMode=billingMode;
    if(demo){article.dataset.rankDemo='';article.setAttribute('aria-label',profile.name+(unavailablePermanent?' · permanente no disponible':' · ejemplo visual'));}
    var surface=element('div','tz-rank-plan-surface');article.appendChild(surface);
    var emblem=element('div','tz-market-card-art tz-rank-plan-emblem');
    var visualProduct=product || variants.monthly || variants.permanent;
    var rankTemplate=root.querySelector('template[data-market-rank-images]'),rankArt=rankTemplate && rankTemplate.content.querySelector('[data-rank-image="'+profile.key+'"]'),rankImage=rankArt?rankArt.getAttribute('src'):visualProduct && visualProduct.image?imageURL(visualProduct.image):'';if(!demo && rankImage)article.dataset.marketImage=rankImage;
    if(rankImage){var img=element('img');img.src=rankImage;img.alt='';img.width=110;img.height=110;img.decoding='async';emblem.appendChild(img);img.addEventListener('error',function(){img.replaceWith(rankEmblem(profile));},{once:true});}else emblem.appendChild(rankEmblem(profile));
    if(!demo){var visualLink=productLink(product,'tz-market-art-link');while(emblem.firstChild)visualLink.appendChild(emblem.firstChild);emblem.appendChild(visualLink);}
    surface.appendChild(emblem);
    var head=element('div','tz-rank-plan-heading');head.appendChild(element('h3','tz-rank-plan-name',profile.name));
    var duration=element('div','tz-rank-duration');duration.setAttribute('role','group');duration.setAttribute('aria-label','Duración de '+profile.name);
    [{id:'monthly',label:'Mensual'},{id:'permanent',label:'Permanente'}].forEach(function(option){var button=element('button','',option.label);button.type='button';button.dataset.rankDuration=option.id;button.setAttribute('aria-pressed',String(billingMode===option.id));button.addEventListener('click',function(){if(option.id===billingMode)return;var next=rankPlan(profile,variants[option.id] || null,category,currency,option.id,variants);article.replaceWith(next);next.querySelector('[data-rank-duration="'+option.id+'"]').focus({preventScroll:true});});duration.appendChild(button);});head.appendChild(duration);
    surface.appendChild(head);
    var features=(demo?profile.features:rankFeatures(product)).slice(0,4),list=element('ul','tz-rank-features');
    features.forEach(function(text){var li=element('li'),tick=element('span','tz-rank-check','✓');tick.setAttribute('aria-hidden','true');li.append(tick,element('span','',text));list.appendChild(li);});
    if(!features.length)list.appendChild(element('li','tz-rank-features-empty','Consulta todas las ventajas de este rango en su contenido.'));surface.appendChild(list);
    var footer=element('div','tz-rank-plan-footer'),cost=element('div','tz-rank-price'),period={short:billingMode==='monthly'?' /mes':''};
    cost.append(element('strong','',unavailablePermanent?'No disponible':demo?money({total_price:profile.price,currency:currency}):money(product)),element('span','tz-rank-period',period.short));cost.classList.add('tz-market-card-price');cost.setAttribute('aria-live','polite');var slot=element('div','tz-market-price-slot');slot.appendChild(cost);footer.appendChild(slot);
    var actions=element('div','tz-rank-actions tz-market-price-actions');
    if(demo){buy=element('button','tz-rank-buy tz-market-price-buy','Próximamente');buy.type='button';buy.disabled=true;}else{buy.classList.add('tz-rank-buy');buy.textContent='Comprar';cart.classList.add('tz-rank-add');}
    actions.appendChild(buy);if(!demo){emblem.appendChild(cart);}slot.appendChild(actions);
    if(!demo){var details=productLink(product,'tz-market-content-link tz-rank-details');details.textContent='Ver todas las ventajas';emblem.appendChild(details);}else{var details=element('span','tz-market-content-link tz-rank-details','Ver todas las ventajas');details.setAttribute('aria-disabled','true');details.title='Disponible al conectar el paquete';emblem.appendChild(details);}
    article.appendChild(footer);return article;
  }
  function rankCategory(category){
    var wrapper=element('div','tz-market-category-products tz-rank-comparison');wrapper.dataset.marketCatalog='';wrapper.dataset.marketCategoryId=String(category.id);wrapper.dataset.marketCategoryName=category.name;
    var products=ordered(category.packages),byTier=new Map(),used=new Set();products.forEach(function(p){var key=rankKey(p.name);if(!key)return;var pair=byTier.get(key) || {},mode=/\b(permanente|permanent|lifetime)\b/i.test(p.name)?'permanent':'monthly';if(mode==='permanent' && p.type==='subscription')return;if(mode==='monthly' && p.type==='subscription' && p.expiry_period && (p.expiry_period.unit!=='month' || Number(p.expiry_period.count)!==1))return;if(!pair[mode]){pair[mode]=p;used.add(p);}byTier.set(key,pair);});
    var currency=(products.find(function(p){return rankKey(p.name);}) || {}).currency || 'USD',grid=element('div','tz-rank-grid');
    rankProfiles.forEach(function(profile){var variants=byTier.get(profile.key) || {},mode=variants.monthly?'monthly':variants.permanent?'permanent':'monthly';grid.appendChild(rankPlan(profile,variants[mode] || null,category,currency,mode,variants));});wrapper.appendChild(grid);
    var extras=products.filter(function(p){return !used.has(p);});if(extras.length){var other=element('div','tz-market-product-grid');extras.forEach(function(p){other.appendChild(card(p,category,false));});wrapper.appendChild(other);}return wrapper;
  }
  // DATOS DE EJEMPLO PARA ZAFIROS Y PASE DE TEMPORADA (se sustituyen automáticamente al existir paquetes en Tebex).
  var zafiroDemoPackages=[
    {id:'demo-zafiros-99',name:'99 Zafiros',total_price:0.99,currency:'USD',type:'single',bonus:0,featured:false,image:'/Assets/zafiro-99.webp'},
    {id:'demo-zafiros-499',name:'499 Zafiros',total_price:4.99,currency:'USD',type:'single',bonus:0,featured:false,image:'/Assets/zafiro-499.webp'},
    {id:'demo-zafiros-1049',name:'1.049 Zafiros',total_price:9.99,currency:'USD',type:'single',bonus:5,featured:false,image:'/Assets/zafiro-1049.webp'},
    {id:'demo-zafiros-2199',name:'2.199 Zafiros',total_price:19.99,currency:'USD',type:'single',bonus:10,featured:true,image:'/Assets/zafiro-2199.webp'},
    {id:'demo-zafiros-4599',name:'4.599 Zafiros',total_price:39.99,currency:'USD',type:'single',bonus:15,featured:false,image:'/Assets/zafiro-4599.webp'},
    {id:'demo-zafiros-7199',name:'7.199 Zafiros',total_price:59.99,currency:'USD',type:'single',bonus:20,featured:false,image:'/Assets/zafiro-7199.webp'}
  ];
  function zafiroDemoCard(p,category){
    var article=element('article','tz-market-card tz-market-card--demo'+(p.featured?' tz-market-card--featured':'')),price=money(p),image=imageURL(p.image || '/Assets/thunder-treasure-clean.webp');
    article.dataset.marketDemo='true';
    article.setAttribute('aria-label',p.name+' · '+price+(p.bonus?' · +'+p.bonus+'% bonificación':' · recarga exacta'));
    var shell=element('div','tz-market-select');
    var art=element('div','tz-market-card-art');
    if(p.bonus>0)art.appendChild(element('span','tz-zafiro-bonus-badge','+'+p.bonus+' % BONUS'));
    var img=element('img');img.src=image;img.alt='';img.width=360;img.height=300;img.loading='lazy';img.decoding='async';
    var artLink=element('span','tz-market-art-link');artLink.appendChild(img);art.appendChild(artLink);
    art.appendChild(element('span','tz-zafiro-amount-label',p.name));
    var buyBtn=element('button','tz-market-buy tz-zafiro-buy-btn',price);
    buyBtn.type='button';
    buyBtn.dataset.demoBuy='true';
    buyBtn.setAttribute('aria-label','Comprar '+p.name+' por '+price);
    art.appendChild(buyBtn);
    shell.appendChild(art);article.appendChild(shell);
    return article;
  }
  function seasonDemoBanner(category){
    var banner=element('article','tz-market-category-banner is-banner-visible tz-season-pass-banner');
    banner.setAttribute('data-market-category-banner','');
    banner.dataset.bannerKind='temporada';
    banner.dataset.marketDemo='true';
    banner.setAttribute('aria-label',(category.name || 'Pase de Temporada')+' · ejemplo visual');
    var backdrop=element('div','tz-market-category-backdrop');backdrop.setAttribute('aria-hidden','true');
    var illu=element('div','tz-market-banner-illustration');illu.setAttribute('aria-hidden','true');
    var artSrc=imageURL('/Assets/simbolo.webp');
    var echo=element('img','tz-market-banner-echo');echo.src=artSrc;echo.alt='';echo.loading='lazy';echo.decoding='async';
    var art=element('img','tz-market-banner-art');art.src=artSrc;art.alt='';art.loading='lazy';art.decoding='async';
    illu.append(echo,art);
    var copy=element('div','tz-season-banner-copy');
    copy.appendChild(element('span','tz-season-banner-kicker','TEMPORADA ACTUAL · EJEMPLO'));
    copy.appendChild(element('h3','tz-season-banner-title','Pase de Temporada'));
    copy.appendChild(element('p','tz-season-banner-desc','Desbloquea recompensas exclusivas, cosméticos y misiones semanales durante toda la temporada.'));
    var footer=element('div','tz-season-banner-footer');
    footer.appendChild(element('strong','tz-season-banner-price',money({total_price:9.99,currency:'USD'})));
    var btn=element('button','tz-market-buy tz-season-banner-btn','Próximamente');btn.type='button';btn.disabled=true;
    footer.appendChild(btn);
    copy.appendChild(footer);
    banner.append(backdrop,illu,copy);
    return banner;
  }
  function renderCategory(category,theme){
    var id=String(category.id).trim();
    if(!Array.isArray(category.packages))throw new Error('Tebex no ha incluido los paquetes de '+category.name+'.');
    var offers=/oferta|pack|paquete/i.test(category.name),ranks=/rango|rank|vip/i.test(category.name),large=offers || ranks;
    if(ranks)return rankCategory(category);
    var wrapper=element('div','tz-market-category-products'+(offers?' tz-market-category-products--offers':'')+(ranks?' tz-market-category-products--ranks':'')+(large?' tz-market-category-products--large':''));
    wrapper.dataset.marketCatalog='';wrapper.dataset.marketCategoryId=id;wrapper.dataset.marketCategoryName=category.name;
    if(theme==='halloween' || eventCategory(category))wrapper.dataset.marketTheme='halloween';
    var grid=element('div','tz-market-product-grid');
    var products=ordered(category.packages.filter(function(p){return p && p.id!==undefined && typeof p.name==='string';}));
    var kind=iconKind(category);
    if(!products.length && kind==='temporada'){
      wrapper.appendChild(seasonDemoBanner(category));
      return wrapper;
    }
    if(!products.length && kind==='zafiros'){
      grid.classList.add('tz-zafiros-grid');
      var demoList=zafiroDemoPackages.map(function(p){return Object.assign({},p);});
      preparePricing(demoList,category);
      demoList.forEach(function(p){grid.appendChild(zafiroDemoCard(p,category));});
      wrapper.appendChild(grid);
      return wrapper;
    }
    preparePricing(products,category);
    var previewEngine=/^(trails?|estelas?)$/i.test(category.name.trim())?window.thunderTrailPreviews:/^glows?$/i.test(category.name.trim())?window.thunderGlowPreviews:/^(etiquetas?|tags?)$/i.test(category.name.trim())?window.thunderTagPreviews:/^auras?$/i.test(category.name.trim())?window.thunderAuraPreviews:/bienvenidas?/i.test(category.name)?window.thunderWelcomePreviews:window.thunderChatColors;
    if(previewEngine && typeof previewEngine.create==='function'){
      var chat=previewEngine.create(products,category,function(product){
        var native=card(product,category,false),image=native.querySelector('.tz-market-card-art img'),buy=native.querySelector('.tz-market-buy'),cart=native.querySelector('.tz-market-quick-cart'),price=native.querySelector('.tz-market-card-price');
        native.replaceChildren();native.className='tz-chatcolors-purchase';var summary=element('div','tz-chatcolors-purchase-summary');
        if(image){var art=element('div','tz-market-card-art');art.appendChild(image);summary.appendChild(art);}var copy=element('div','tz-chatcolors-price-copy');copy.appendChild(element('strong','',product.name));copy.appendChild(price);summary.appendChild(copy);
        var actions=element('div','tz-chatcolors-actions');buy.textContent='Comprar';actions.appendChild(buy);actions.appendChild(cart);native.append(summary,actions);return native;
      });
      if(chat){grid.appendChild(chat.node);products=products.filter(function(p){return !chat.consumed.has(p);});}
    }
    function banner(p){return !large && /^pack\s+\S/i.test(p.name.trim());}
    // Cada paquete de Tebex conserva su tarjeta, precio y ruta de compra propios.
    products.forEach(function(p){grid.appendChild(card(p,category,banner(p)));});
    if(!grid.children.length){var empty=element('p','tz-market-empty','No hay paquetes disponibles en esta categoría.');empty.setAttribute('role','status');grid.appendChild(empty);}
    wrapper.appendChild(grid);return wrapper;
  }
  function normal(value){return String(value || '').normalize('NFD').replace(/[\u0300-\u036f]/g,'').toLowerCase().replace(/[^a-z0-9]/g,'');}
  function slug(value){
    var text=String(value || '');
    try{text=new URL(text,location.origin).pathname;}catch(_){}
    text=text.replace(/^\/category\//,'').replace(/^\/+|\/+$/g,'');
    try{return decodeURIComponent(text);}catch(_){return text;}
  }
  function eventCategory(category){return /halloween|hallowen|evento/i.test(category.name+' '+(category.slug || ''));}
  function iconKind(category){
    var name=normal(category.name);
    if(eventCategory(category))return 'halloween';
    if(/llave|key/.test(name))return 'llaves';
    if(/temporada|pase|season/.test(name))return 'temporada';
    if(/oferta|pack|paquete/.test(name))return 'ofertas';
    if(/rango|rank|vip/.test(name))return 'rangos';
    if(/zafiro|gema|moneda/.test(name))return 'zafiros';
    if(/cosm|estilo/.test(name))return 'cosmeticos';
    return 'extras';
  }
  function matchLegacy(section,all){
    var oldId=section.id.replace('market-category-','');
    if(all.has(oldId))return all.get(oldId);
    var oldSlug=slug(section.dataset.marketUrl),name=normal(section.querySelector('h2')?.textContent);
    var values=Array.from(all.values());
    var matches=values.filter(function(c){return c.slug && slug(c.slug)===oldSlug;});
    if(matches.length!==1)matches=values.filter(function(c){return name && normal(c.name)===name;});
    return matches.length===1?matches[0]:null;
  }
  root.thunderResolveCategory=function(value){return aliases.get(value) || value;};
  root.thunderPrepareCatalog=async function(){
    var all=await categories(),container=root.querySelector('.tz-market-catalog'),nav=root.querySelector('.tz-market-side-list');
    if(!container)throw new Error('Falta la estructura de la página Tienda.');
    pricing.clear();
    var icons=new Map(),iconTemplate=root.querySelector('[data-market-category-icons]');
    if(iconTemplate)iconTemplate.content.querySelectorAll('[data-kind]').forEach(function(img){icons.set(img.dataset.kind,img.getAttribute('src'));});
    catalogIcons=icons;configureHierarchy(all);
    // Guardar únicamente equivalencias inequívocas para enlaces antiguos de portada.
    legacySections.forEach(function(section){
      var matched=matchLegacy(section,all);
      if(matched)aliases.set(section.id,'market-category-'+String(matched.id).trim());
    });
    var roots=(catalogChildren.get('') || []).slice().sort(function(a,b){return Number(eventCategory(b))-Number(eventCategory(a));});
    var sections=document.createDocumentFragment(),links=document.createDocumentFragment(),seen=new Set(),navSeen=new Set();
    roots.forEach(function(category){if(!seen.has(String(category.id)))sections.appendChild(categorySection(category,all,seen,false));});
    function addLink(category,depth,target){
      var key=String(category.id);if(navSeen.has(key))return;navSeen.add(key);
      var id='market-category-'+key,title=categoryLabel(category);aliases.set(id,id);if(category.slug)aliases.set('market-slug-'+slug(category.slug),id);
      var link=element('a',depth?'tz-market-side-child':'');link.href='#'+id;link.dataset.marketJump=id;
      {
        var mark=element('span','tz-market-nav-mark');mark.setAttribute('aria-hidden','true');var image=element('img');
        var fallbackIcon=icons.get(iconKind(category)) || root.dataset.marketFallbackImage,configuredIcon=categoryImage(category,all);
        image.src=imageURL(configuredIcon || fallbackIcon);if(configuredIcon)image.addEventListener('error',function(){this.src=imageURL(fallbackIcon);},{once:true});
        image.alt='';image.width=60;image.height=60;image.loading='lazy';image.decoding='async';mark.appendChild(image);link.appendChild(mark);
      }
      link.appendChild(element('span','',title));target.appendChild(link);
      var children=catalogChildren.get(key)||[];
      if(children.length){var submenu=element('div','tz-market-nav-children');submenu.id='market-nav-children-'+key;submenu.setAttribute('aria-label','Subcategorías de '+category.name);target.appendChild(submenu);children.forEach(function(child){addLink(child,depth+1,submenu);});}
    }
    roots.forEach(function(category){var group=element('div','tz-market-nav-group');group.dataset.marketNavGroup=String(category.id);addLink(category,0,group);links.appendChild(group);});
    if(!roots.length){var empty=element('p','tz-market-empty','No hay categorías disponibles en el catálogo de Tebex.');empty.setAttribute('role','status');sections.appendChild(empty);}
    // Sustituir a la vez: ningún ID de la plantilla se usa para buscar paquetes de la API.
    container.replaceChildren(...[catalogRewardsBanner,catalogRecentPurchases,sections].filter(Boolean));if(nav)nav.replaceChildren(links);
    document.querySelectorAll('a[href]').forEach(function(link){
      try{var url=new URL(link.href,location.href);if(url.origin!==location.origin || !/^\/(tienda\/?)?$/.test(url.pathname))return;var id=aliases.get(url.hash.slice(1));if(id){url.hash=id;link.href=url.pathname+url.search+url.hash;}}catch(_){}
    });
    var current=aliases.get(location.hash.slice(1));
    if(current && location.hash!=='#'+current)history.replaceState(null,'',location.pathname+location.search+'#'+current);
    document.dispatchEvent(new CustomEvent('thunder:catalog-updated',{detail:{root:container}}));
  };
  root.thunderLoadCatalog=async function(section){
    var all=await categories(),id=section.dataset.marketCategoryId || root.thunderResolveCategory(section.id).replace('market-category-',''),category=all.get(String(id));
    if(!category)throw new Error('La sección no pertenece al catálogo cargado. Actualiza la vista previa.');
    var body=sectionBody(category,all,new Set([String(category.id)])),fragment=document.createDocumentFragment();while(body.firstChild)fragment.appendChild(body.firstChild);return fragment;
  };
})();
