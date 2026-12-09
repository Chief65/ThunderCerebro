/* Selección de invitado. Solo IDs y cantidades se envían a Tebex después del login. */
(function(){
 'use strict';
 function boot(){
  if(window.tzGuestCart)return;
  var key='thunder-guest-cart-v1',cart={items:[],checkout:false,job:null,user:''},busy=false,frame=0,originals=new WeakMap();
  function el(tag,cls,text){var n=document.createElement(tag);if(cls)n.className=cls;if(text!==undefined)n.textContent=text;return n;}
  function nativeState(doc){return (doc || document).getElementById('tz-basket-state');}
  function user(){var s=nativeState();return s?s.dataset.user || '':'';}
  function quantity(doc,id){var s=nativeState(doc);if(!s)return 0;var row=Array.from(s.querySelectorAll('[data-basket-package]')).find(function(n){return n.dataset.basketPackage===id;});return row?Number(row.dataset.quantity)||0:0;}
  function minor(value){var m=String(value===undefined?'':value).match(/^(\d+)(?:\.(\d+))?$/);if(!m)return null;var f=(m[2] || '').replace(/0+$/,'');if(f.length>2)return null;var n=Number(m[1])*100+Number(f.padEnd(2,'0'));return Number.isSafeInteger(n)?n:null;}
  function money(n,currency){try{return new Intl.NumberFormat('en-US',{style:'currency',currency:currency,currencyDisplay:'narrowSymbol'}).format(n/100);}catch(_){return 'A confirmar';}}
  function valid(item){return item && /^[A-Za-z0-9_-]{1,80}$/.test(item.id) && ['single','subscribe'].includes(item.type) && Number.isInteger(item.qty) && item.qty>0 && item.qty<=99 && typeof item.name==='string' && item.name.length<=180 && /^[A-Z]{3}$/.test(item.currency) && (item.price===null || Number.isSafeInteger(item.price) && item.price>=0);}
  function persist(){sessionStorage.setItem(key,JSON.stringify(cart));}
  try{var saved=JSON.parse(sessionStorage.getItem(key) || 'null');if(saved && Array.isArray(saved.items) && saved.items.length<=100 && saved.items.every(valid)){cart={items:saved.items,checkout:saved.checkout===true,user:typeof saved.user==='string'?saved.user:'',job:saved.job || null};if(cart.job && (!Number.isSafeInteger(cart.job.target) || !Number.isSafeInteger(cart.job.before) || cart.job.before<0 || cart.job.target<1 || cart.job.target>cart.job.before+99 || !['adding','options','updating'].includes(cart.job.phase) || !cart.items.some(function(i){return i.id===cart.job.id && i.type===cart.job.type;}))){cart.job={phase:'invalid'};cart.checkout=false;}}}catch(_){}
  function address(item){return '/checkout/packages/add/'+encodeURIComponent(item.id)+'/'+item.type;}
  function pendingQuantity(item){var job=cart.job;if(job && job.id===item.id && job.type===item.type && Number.isSafeInteger(job.target))return Math.max(0,job.target-quantity(document,item.id));return item.qty;}
  function report(message){var d=document.getElementById('tzCartDrawer'),body=d && d.querySelector('.tz-cart-drawer-body');if(!body)return;var p=body.querySelector('[data-guest-error]');if(!p){p=el('p','tz-theme-error');p.dataset.guestError='';p.setAttribute('role','alert');body.prepend(p);}p.textContent=message;if(window.tzOpenCartDrawer)window.tzOpenCartDrawer();}
  function add(button){
   if(cart.job){report('Hay una operación pendiente de confirmar. Revisa el carrito de Tebex antes de cambiar esta selección.');return;}
   var url=new URL(button.dataset.addUrl || button.href,location.origin),m=url.pathname.match(/^\/checkout\/packages\/add\/([^/]+)\/(single|subscribe)$/);
   if(url.origin!==location.origin || !m)return;
   var scope=button.closest('[data-market-product]'),id=decodeURIComponent(m[1]);
   var name=scope?scope.dataset.marketName:button.dataset.guestName;
   var price=scope?minor(scope.dataset.marketPriceRaw):minor(button.dataset.guestPrice);
   var currency=scope?scope.dataset.marketCurrency:button.dataset.guestCurrency;
   var image=scope?scope.dataset.marketImage:button.dataset.guestImage;
   var locked=m[2]==='subscribe' || (scope?scope.dataset.marketDisableQuantity:button.dataset.guestDisableQuantity)==='true';
   var item={id:id,type:m[2],qty:1,name:String(name || 'Paquete').slice(0,180),price:price,currency:String(currency || 'USD').toUpperCase(),image:image || '',locked:locked};
   if(!valid(item)){report('No se pudo preparar este paquete. Abre su contenido para revisar las opciones.');return;}
   if(cart.items.length && cart.items[0].currency!==item.currency){report('Tu selección utiliza otra moneda. Revisa el carrito antes de añadir este paquete.');return;}
   var backup=JSON.stringify(cart),same=cart.items.find(function(n){return n.id===id && n.type===item.type;});
   if(same){if(!same.locked)same.qty=Math.min(99,same.qty+1);}else{if(cart.items.length>=100){report('Revisa tu selección antes de añadir más paquetes.');return;}cart.items.push(item);}
   try{persist();}catch(_){cart=JSON.parse(backup);report('El navegador no permite guardar tu selección. Habilita el almacenamiento de la tienda para conservarla al identificarte.');return;}
   render();if(window.tzAnimateCartAdd)window.tzAnimateCartAdd(button);if(window.tzCloseModal)window.tzCloseModal();
  }
  function total(){var s=nativeState(),currency=cart.items[0]?cart.items[0].currency:s?s.dataset.currency:'USD';var sum=s?minor(s.dataset.totalRaw):0;if(sum===null && (!s || !quantitySum(s)))sum=0;if(s && quantitySum(s)>0 && s.dataset.currency!==currency)sum=null;
   cart.items.forEach(function(i){var qty=pendingQuantity(i);if(sum!==null){if(i.price===null || !Number.isSafeInteger(sum+i.price*qty))sum=null;else sum+=i.price*qty;}});return {amount:sum,currency:currency};}
  function quantitySum(s){return Array.from(s.querySelectorAll('[data-quantity]')).reduce(function(n,r){return n+(Number(r.dataset.quantity)||0);},0);}
  function render(){
   var drawer=document.getElementById('tzCartDrawer');if(!drawer)return;
   var body=drawer.querySelector('.tz-cart-drawer-body'),footer=drawer.querySelector('.tz-cart-drawer-footer'),s=nativeState();if(!body || !footer)return;
   var holder=body.querySelector('[data-guest-items]');if(holder)holder.remove();
   var empty=body.querySelector('.tz-cart-empty-state');if(empty)empty.hidden=cart.items.length>0;
   var t=total(),display=t.amount===null?'A confirmar':money(t.amount,t.currency),count=cart.items.reduce(function(n,i){return n+pendingQuantity(i);},s?quantitySum(s):0);
   if(cart.items.length){
    holder=el('div','tz-cart-items-list');holder.dataset.guestItems='';
    cart.items.forEach(function(i){
     var pending=pendingQuantity(i);if(!pending)return;
     var row=el('div','tz-cart-item-card'),main=el('div','tz-cart-item-main'),image=el('div','tz-cart-item-icon');
     try{var src=new URL(i.image,location.origin);if(src.protocol==='https:' || src.origin===location.origin){var img=el('img');img.src=src.href;img.alt='';img.width=44;img.height=44;img.style.objectFit='contain';image.appendChild(img);}}catch(_){}
     var info=el('div','tz-cart-item-details');info.appendChild(el('span','tz-cart-item-name',i.name));info.appendChild(el('div','tz-cart-item-meta','Cant: '+pending+' · '+(i.price===null?'A confirmar':money(i.price*pending,i.currency))));
     if(!i.locked){var qty=el('div','tz-checkout-qty-control');['minus','add'].forEach(function(action){var b=el('button','tz-checkout-qty-btn',action==='add'?'+':'−');b.type='button';b.dataset.guestQty=action;b.dataset.guestId=i.id;b.dataset.guestType=i.type;b.setAttribute('aria-label',(action==='add'?'Aumentar':'Disminuir')+' cantidad de '+i.name);b.disabled=busy || !!cart.job;qty.appendChild(b);if(action==='minus')qty.appendChild(el('span','',String(pending)));});info.appendChild(qty);}
     main.append(image,info);var remove=el('button','tz-cart-item-remove','×');remove.type='button';remove.dataset.guestRemove=i.id;remove.dataset.guestType=i.type;remove.setAttribute('aria-label','Eliminar '+i.name);remove.style.cssText='background:transparent;border:0;cursor:pointer';remove.disabled=busy;row.append(main,remove);holder.appendChild(row);
    });
    var note=el('small','tz-cart-item-meta',busy?'Preparando tu carrito en Tebex…':'Selección guardada en este navegador. Tebex confirma el total al finalizar.');note.setAttribute('role','status');holder.appendChild(note);
    var rewards=body.querySelector('[data-thunder-rewards-cart]');body.insertBefore(holder,rewards || null);
   }
   var checkout=footer.querySelector('.tz-cart-checkout-btn');
   if(checkout){if(!originals.has(checkout))originals.set(checkout,{id:checkout.id,disabled:checkout.hasAttribute('disabled')});var original=originals.get(checkout);
    if(cart.items.length){checkout.dataset.guestCheckout='';checkout.removeAttribute('disabled');checkout.setAttribute('aria-busy',String(busy));}
    else{delete checkout.dataset.guestCheckout;checkout.removeAttribute('aria-busy');if(original.disabled)checkout.setAttribute('disabled','');else checkout.removeAttribute('disabled');}
   }
   var label=footer.querySelector('.tz-cart-total-label');if(label)label.textContent=cart.items.length?'Total estimado':'Total';
   var confirmed=s?minor(s.dataset.totalRaw):null;
   var confirmedDisplay=s?(confirmed===null?s.dataset.totalDisplay:money(confirmed,s.dataset.currency || 'USD')):'';
   document.querySelectorAll('[data-tz-drawer-total],[data-tz-cart-total],#tzDrawerTotalPrice').forEach(function(n){n.textContent=cart.items.length?display:confirmedDisplay;});
   if(window.tzUpdateCartCount)window.tzUpdateCartCount(count,cart.items.length?display:confirmedDisplay);
   var virtual=document.getElementById('tz-guest-basket-state');if(virtual)virtual.remove();
   if(cart.items.length){virtual=el('div');virtual.id='tz-guest-basket-state';virtual.hidden=true;virtual.dataset.totalRaw=t.amount===null?'':(t.amount/100).toFixed(2);virtual.dataset.currency=t.currency;virtual.dataset.user=s?s.dataset.user:'';virtual.dataset.ident=s?s.dataset.ident:'guest';cart.items.forEach(function(i){var row=el('span');row.dataset.basketPackage=i.id;row.dataset.quantity=String(pendingQuantity(i));virtual.appendChild(row);});document.body.appendChild(virtual);}
   document.dispatchEvent(new CustomEvent('thunder:guest-basket-updated'));
   if(!cart.items.length)body.querySelectorAll('[data-guest-error]').forEach(function(n){n.remove();});
  }
  function schedule(){if(!frame)frame=requestAnimationFrame(function(){frame=0;render();});}
  function checkout(){
   if(busy)return;cart.checkout=true;try{persist();}catch(_){report('No se pudo conservar la selección para iniciar sesión.');return;}
   if(!user()){if(window.tzCloseCartDrawer)window.tzCloseCartDrawer();if(window.tzOpenLoginModal)window.tzOpenLoginModal();else location.assign('/login');return;}
   transfer().then(function(done){if(done)location.assign('/checkout/basket');});
  }
  async function responseDoc(response){
   if(!response.ok)throw new Error('Tebex no confirmó el cambio. Tu selección sigue guardada.');
   var doc=new DOMParser().parseFromString(await response.text(),'text/html'),state=nativeState(doc);
   if(response.headers && response.headers.get('x-package-action-status')==='failed')throw new Error('Tebex rechazó este paquete. Revisa sus condiciones en el carrito.');
   if(!state || state.dataset.user!==cart.user)throw new Error('No se pudo confirmar el carrito de esta cuenta. Revisa tu selección antes de continuar.');
   return doc;
  }
  function commit(doc){if(window.tzSyncBasket)window.tzSyncBasket(doc);else throw new Error('No se pudo actualizar el carrito confirmado.');}
  function finishItem(item){cart.items=cart.items.filter(function(i){return !(i.id===item.id && i.type===item.type);});cart.job=null;persist();render();}
  async function transfer(){
   if(busy || !user())return false;
   if(cart.user && cart.user!==user()){report('Esta selección quedó pendiente en otra cuenta. Revisa los productos antes de continuar.');return false;}
   cart.user=user();busy=true;var payment=document.getElementById('tebex-checkout');if(payment)payment.inert=true;render();
   try{
    while(cart.items.length){
     var item=cart.items[0],before=quantity(document,item.id),target=item.locked?1:before+item.qty,doc;
     if(cart.job){
      if(cart.job.id!==item.id || cart.job.type!==item.type)throw new Error('Revisa el carrito pendiente antes de continuar.');
      if(before>=cart.job.target){finishItem(item);continue;}
      if(cart.job.phase==='options' && document.querySelector('form.store-product-options,.store-product-options form'))return false;
      throw new Error('La última operación no quedó confirmada. Revisa el carrito de Tebex antes de repetirla; no se ha vuelto a añadir el paquete.');
     }
     if(item.locked && before>=1){finishItem(item);continue;}
     cart.job={id:item.id,type:item.type,before:before,target:target,phase:'adding'};persist();
     var response=await fetch(address(item),{credentials:'same-origin',cache:'no-store'});
     doc=await responseDoc(response);
     if(doc.querySelector('form.store-product-options,.store-product-options form,[data-popup].store-product-options') && quantity(doc,item.id)<=before){
      cart.job.phase='options';persist();var next=new URL(response.url || address(item),location.origin);if(next.origin!==location.origin)throw new Error('Tebex requiere revisar las opciones del paquete.');location.assign(next.href);return false;
     }
     if(quantity(doc,item.id)>0)commit(doc);
     if(quantity(doc,item.id)<target){
      var form=doc.querySelector('form[data-tz-quantity-form][action="/checkout/update"]'),input=form && Array.from(form.elements).find(function(n){return n.name==='quantity['+item.id+']';});
      if(!input || input.type==='hidden' || input.max && target>Number(input.max))throw new Error('Este paquete tiene límites u opciones que debes revisar en el carrito de Tebex.');
      var params=new URLSearchParams();Array.from(form.elements).forEach(function(n){if(n.name && !n.disabled && !['button','submit','file'].includes(n.type))params.append(n.name,n.name===input.name?String(target):n.value);});
      cart.job.phase='updating';persist();doc=await responseDoc(await fetch('/checkout/update',{method:'POST',body:params,credentials:'same-origin',cache:'no-store'}));
     }
     if(quantity(doc,item.id)<target)throw new Error('Tebex no confirmó todas las unidades. Revisa tu carrito antes de continuar.');
     commit(doc);finishItem(item);
    }
    cart.checkout=false;cart.user='';persist();return true;
   }catch(error){report(error.message);return false;}
   finally{busy=false;render();}
  }
  document.addEventListener('click',function(e){
   if(e.defaultPrevented || e.button!==0 || e.ctrlKey || e.metaKey || e.shiftKey || e.altKey || !(e.target instanceof Element))return;
   var target=e.target,remove=target.closest('[data-guest-remove]'),qty=target.closest('[data-guest-qty]');
   if(remove || qty){e.preventDefault();e.stopImmediatePropagation();if(busy)return;
    var backup=JSON.stringify(cart);
    var id=remove?remove.dataset.guestRemove:qty.dataset.guestId,type=(remove || qty).dataset.guestType;
    if(remove){cart.items=cart.items.filter(function(i){return i.id!==id || i.type!==type;});if(cart.job && cart.job.id===id && cart.job.type===type)cart.job=null;}
    else{if(cart.job)return;var item=cart.items.find(function(i){return i.id===id && i.type===type;});if(item)item.qty=Math.min(99,Math.max(1,item.qty+(qty.dataset.guestQty==='add'?1:-1)));}
    if(!cart.items.length){cart.checkout=false;cart.job=null;cart.user='';}
    try{persist();}catch(_){cart=JSON.parse(backup);report('No se pudo guardar el cambio en este navegador. La selección anterior se ha conservado.');}render();
    if(qty){var focus=Array.from(document.querySelectorAll('[data-guest-qty]')).find(function(n){return n.dataset.guestId===id && n.dataset.guestType===type && n.dataset.guestQty===qty.dataset.guestQty;});if(focus)focus.focus({preventScroll:true});}
    return;
   }
   var final=target.closest('[data-guest-checkout]');
   if(final && cart.items.length){e.preventDefault();e.stopImmediatePropagation();checkout();return;}
   var addButton=target.closest('.tz-btn-add-cart[data-add-url],.tz-market-quick-cart');
   if(addButton && !user()){e.preventDefault();e.stopImmediatePropagation();add(addButton);}
  },true);
  document.addEventListener('thunder:basket-updated',schedule);
  window.tzGuestCart={refresh:schedule,transfer:transfer,add:add};render();
  if(cart.checkout && cart.items.length && user())transfer().then(function(done){if(done)location.assign('/checkout/basket');});
 }
 if(document.readyState==='loading')document.addEventListener('DOMContentLoaded',boot,{once:true});else boot();
})();
