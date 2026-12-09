(function(){
 'use strict';
 function boot(){
  var cfg=window.thunderRewardsConfig;
  if(!cfg || cfg.mode!=='preview' || window.thunderRewardsPreview)return;
  var tiers=Array.isArray(cfg.tiers)?cfg.tiers:[];
  if(!tiers.length || !tiers.every(function(t,i){return Number.isSafeInteger(t.thresholdMinor) && t.thresholdMinor>0 && (!i || t.thresholdMinor>tiers[i-1].thresholdMinor) && Array.isArray(t.options) && t.options.length;}))return;
  var max=tiers[tiers.length-1].thresholdMinor,override=null,selection=null,context='',signature='',views=new WeakMap(),frame=0,dialog,trigger,saved;
  var key='thunder-rewards-visual-choice';
  try{saved=JSON.parse(sessionStorage.getItem(key) || 'null');}catch(_){}
  function el(tag,cls,text){var n=document.createElement(tag);if(cls)n.className=cls;if(text!==undefined)n.textContent=text;return n;}
  function money(n){return new Intl.NumberFormat('en-US',{style:'currency',currency:cfg.currency,currencyDisplay:'narrowSymbol'}).format(n/100);}
  function cents(raw){var m=String(raw || '').match(/^(\d+)(?:\.(\d+))?$/);if(!m)return null;var fraction=(m[2] || '').replace(/0+$/,'');if(fraction.length>2)return null;var n=Number(m[1])*100+Number(fraction.padEnd(2,'0'));return Number.isSafeInteger(n)?n:null;}
  // Identificador local de maqueta; nunca es una prueba de identidad ni de pago.
  function hash(text){var n=2166136261;for(var i=0;i<text.length;i++){n^=text.charCodeAt(i);n=Math.imul(n,16777619);}return String(n>>>0);}
  function snapshot(){
   var s=document.getElementById('tz-guest-basket-state') || document.getElementById('tz-basket-state'),items=s?Array.from(s.querySelectorAll('[data-basket-package]')).map(function(n){return n.dataset.basketPackage+':'+n.dataset.quantity;}).sort():[];
   return {amount:s?cents(s.dataset.totalRaw):null,currency:s?s.dataset.currency:'',hasItems:items.length>0,context:hash(cfg.campaignId+'|'+(s?s.dataset.ident+'|'+s.dataset.user:'')),signature:(s?s.dataset.totalRaw+'|'+s.dataset.currency:'')+'|'+items.join(',')};
  }
  function save(){try{if(selection)sessionStorage.setItem(key,JSON.stringify({campaign:cfg.campaignId,context:context,tier:selection.tier,option:selection.option}));else sessionStorage.removeItem(key);}catch(_){} }
  function quote(amount){var tier=null,next=null;tiers.forEach(function(t){if(amount>=t.thresholdMinor)tier=t;else if(!next)next=t;});return {tier:tier,next:next};}
  function icon(kind){
   var s=document.createElementNS('http://www.w3.org/2000/svg','svg');s.setAttribute('viewBox','0 0 24 24');s.setAttribute('fill','none');s.setAttribute('stroke','currentColor');s.setAttribute('stroke-width','1.7');s.setAttribute('stroke-linecap','round');s.setAttribute('stroke-linejoin','round');s.setAttribute('aria-hidden','true');
   var p=document.createElementNS(s.namespaceURI,'path');p.setAttribute('d',kind==='key'?'M14 5a5 5 0 1 1 4 8l-2 2h-3v3h-3v3H5v-5l8-8M17 7h.01':'m12 2 2.8 6.8L22 12l-7.2 3.2L12 22l-2.8-6.8L2 12l7.2-3.2z');s.appendChild(p);return s;
  }
  function details(button,focusTier){
   if(!dialog){
    dialog=el('dialog','tz-rewards-dialog');dialog.setAttribute('aria-labelledby','tz-rewards-details-title');
    var close=el('button','tz-rewards-close','×');close.type='button';close.setAttribute('aria-label','Cerrar detalles');close.addEventListener('click',function(){if(dialog.close)dialog.close();else{dialog.removeAttribute('open');if(trigger)trigger.focus();}});
    var title=el('h3','tz-rewards-title',cfg.text.title);title.id='tz-rewards-details-title';dialog.append(close,title,el('span','tz-rewards-preview',cfg.text.preview));
    tiers.forEach(function(t){var row=el('div','tz-rewards-detail-row');row.dataset.rewardTierDetail=t.id;row.append(el('strong','',t.name+' · '+money(t.thresholdMinor)),el('p','',t.options.map(function(o){return o.quantity+' '+o.name.toLowerCase();}).join(' o ')));if(t.couponPercent)row.appendChild(el('small','','Cupón propuesto del '+t.couponPercent+' % para otra compra · '+cfg.couponDays+' días.'));dialog.appendChild(row);});
    dialog.append(el('p','tz-rewards-fine',cfg.text.conditions),el('p','tz-rewards-fine',cfg.text.notice));
    dialog.addEventListener('click',function(e){if(e.target===dialog && dialog.close){var r=dialog.getBoundingClientRect();if(e.clientX<r.left || e.clientX>r.right || e.clientY<r.top || e.clientY>r.bottom)dialog.close();}});
    dialog.addEventListener('close',function(){if(trigger && trigger.isConnected)trigger.focus({preventScroll:true});});document.body.appendChild(dialog);
   }
   dialog.querySelector('#tz-rewards-details-title').textContent=focusTier?'Recompensa '+focusTier.name:cfg.text.title;dialog.querySelectorAll('[data-reward-tier-detail]').forEach(function(row){row.hidden=!!focusTier && row.dataset.rewardTierDetail!==focusTier.id;});
   trigger=button;if(dialog.showModal){if(!dialog.open)dialog.showModal();}else dialog.setAttribute('open','');dialog.querySelector('button').focus();
  }
  function detailsButton(text){var b=el('button','tz-rewards-link',text);b.type='button';b.addEventListener('click',function(){details(b);});return b;}
  function mount(host){
   var v=views.get(host);if(v)return v;
   var card=el('div','tz-rewards-card'),heading=el('div','tz-rewards-heading');heading.append(el('h4','tz-rewards-title',cfg.text.title),el('span','tz-rewards-preview',cfg.text.preview));card.appendChild(heading);
   var amount=el('p','tz-rewards-amount'),track=el('div','tz-rewards-track'),fill=el('div','tz-rewards-fill');track.setAttribute('role','progressbar');track.setAttribute('aria-label','Progreso de la simulación');track.setAttribute('aria-valuemin','0');track.setAttribute('aria-valuemax',String(max));track.appendChild(fill);card.append(amount,track);
   var milestones=el('ol','tz-rewards-milestones');milestones.setAttribute('aria-label','Niveles de la propuesta');
   tiers.forEach(function(t,i){var item=el('li',i===tiers.length-1?'tz-rewards-last':'');item.style.left=(t.thresholdMinor/max*100)+'%';item.append(el('span','tz-rewards-dot'),el('strong','',t.name),el('small','',money(t.thresholdMinor)));milestones.appendChild(item);});card.appendChild(milestones);
   var message=el('p','tz-rewards-message'),remaining=el('p','tz-rewards-remaining');message.setAttribute('role','status');message.setAttribute('aria-live','polite');card.append(message,remaining);
   var choices=el('fieldset','tz-rewards-choices'),coupon=el('p','tz-rewards-coupon');card.append(choices,coupon);
   var demo=el('details','tz-rewards-demo');demo.appendChild(el('summary','','Probar niveles'));var tests=el('div','tz-rewards-demo-buttons');
   cfg.demoAmountsMinor.forEach(function(n){var b=el('button','',money(n));b.type='button';b.dataset.rewardDemo=String(n);b.addEventListener('click',function(){override=n;render();});tests.appendChild(b);});
   var reset=el('button','','Usar mi carrito');reset.type='button';reset.addEventListener('click',function(){override=null;render();});tests.appendChild(reset);demo.appendChild(tests);card.appendChild(demo);
   var bottom=el('div','tz-rewards-bottom');bottom.append(el('small','',cfg.text.notice),detailsButton('Condiciones'));card.appendChild(bottom);host.appendChild(card);host.hidden=false;
   v={amount:amount,track:track,fill:fill,milestones:milestones,message:message,remaining:remaining,choices:choices,coupon:coupon,tier:null};views.set(host,v);return v;
  }
  function updateChoices(v,tier){
   var id=tier?tier.id:'';
   if(v.tier!==id){v.tier=id;v.choices.replaceChildren();if(tier){
    v.choices.appendChild(el('legend','','Elige una opción · '+tier.name));
    tier.options.forEach(function(o){var label=el('label','tz-rewards-option'),input=el('input');input.type='radio';input.name='thunder-rewards-preview';input.value=o.id;
     var copy=el('span','tz-rewards-option-copy');copy.append(el('strong','',String(o.quantity)),el('span','',o.name));label.append(input,icon(o.icon),copy);v.choices.appendChild(label);
     input.addEventListener('change',function(){selection={tier:tier.id,option:o.id};save();render();});
    });
   }}
   v.choices.hidden=!tier;v.choices.querySelectorAll('input').forEach(function(n){n.checked=!!selection && selection.tier===id && selection.option===n.value;n.closest('label').classList.toggle('is-selected',n.checked);});
  }
  function renderHome(){document.querySelectorAll('[data-thunder-rewards-home]').forEach(function(host){
   if(!cfg.showHome || views.has(host))return;var box=el('div','tz-rewards-home-inner'),copy=el('div');copy.append(el('span','tz-rewards-preview',cfg.text.preview),el('h3','tz-rewards-title',cfg.text.homeTitle),el('p','',cfg.text.homeDescription));
   var levels=el('div','tz-rewards-home-levels');tiers.forEach(function(t){var n=el('span');n.append(el('strong','',t.name),el('small','',money(t.thresholdMinor)));levels.appendChild(n);});box.append(copy,levels,detailsButton('Ver recompensas'));host.appendChild(box);host.hidden=false;views.set(host,{});
  });}
  function rewardImage(host,tier,index){
   if(tier.image)return tier.image;
   var key=['rewardBronze','rewardSilver','rewardGold','rewardDiamond'][index],assets=window.thunderRewardsImages || {};
   return assets[key] || host.dataset[key] || (index===3?(assets.rewardGold || host.dataset.rewardGold):'') || host.dataset.rewardPig;
  }
  function tierSymbol(unlocked){
   var svg=document.createElementNS('http://www.w3.org/2000/svg','svg');svg.setAttribute('viewBox','0 0 24 24');svg.setAttribute('fill','none');svg.setAttribute('stroke','currentColor');svg.setAttribute('stroke-width','1.8');svg.setAttribute('stroke-linecap','round');svg.setAttribute('stroke-linejoin','round');svg.setAttribute('aria-hidden','true');var path=document.createElementNS(svg.namespaceURI,'path');path.setAttribute('d',unlocked?'m5 12 4 4L19 6':'M6 10h12v11H6zM8 10V6a4 4 0 0 1 8 0v4M12 14v3');svg.appendChild(path);return svg;
  }
  function bannerView(host){
   var v=views.get(host);if(v)return v;
   host.id='market-category-rewards';host.classList.add('tz-market-section','tz-reward-category');host.dataset.marketSection='';host.dataset.marketLoadState='ready';host.setAttribute('aria-labelledby','tzRewardCategoryTitle');
   var box=el('header','tz-market-section-heading tz-market-category-banner tz-reward-category-header');box.dataset.marketCategoryBanner='';box.dataset.bannerKind='rewards';
   var backdrop=el('div','tz-market-category-backdrop');backdrop.setAttribute('aria-hidden','true');var title=el('h2','','GASTA Y GANA');title.id='tzRewardCategoryTitle';box.append(backdrop,title);
   var art=el('div','tz-market-banner-illustration');art.setAttribute('aria-hidden','true');['tz-market-banner-echo','tz-market-banner-art'].forEach(function(cls){var image=el('img',cls);image.src=host.dataset.rewardPig;image.alt='';image.decoding='async';image.draggable=false;art.appendChild(image);});box.appendChild(art);
   var content=el('div','tz-market-section-content'),products=el('div','tz-market-category-products'),grid=el('div','tz-market-product-grid tz-rewards-tier-grid'),items=[];
   tiers.forEach(function(t,i){
    var card=el('article','tz-market-card tz-reward-package');card.dataset.rewardTier=t.id;var assets=window.thunderRewardsImages || {};if(i===3 && !t.image && !assets.rewardDiamond && !host.dataset.rewardDiamond)card.dataset.rewardImageFallback='gold';card.style.setProperty('--reward-tier-color',['#d99a68','#d3e2ef','#ffcf00','#69d9ff'][i] || '#ffcf00');
    var media=el('div','tz-market-card-art'),open=el('button','tz-market-art-link tz-reward-package-open');open.type='button';open.setAttribute('aria-label','Ver recompensa '+t.name);
    var image=el('img','tz-reward-package-image');image.src=rewardImage(host,t,i);image.alt='Regalo de nivel '+t.name;image.width=image.height=512;image.decoding='async';image.draggable=false;open.appendChild(image);open.addEventListener('click',function(){details(open,t);});
    var badge=el('span','tz-reward-tier-badge'),badgeLabel=el('span');badge.append(tierSymbol(false),badgeLabel);var number=el('span','tz-reward-tier-number','NIVEL '+(i+1));
    var info=el('button','tz-market-content-link');info.type='button';info.textContent='Ver recompensa';info.addEventListener('click',function(){details(info,t);});media.append(open,number,badge,info);
    var copy=el('div','tz-market-card-copy'),name=el('h3','','Recompensa de '+t.name),price=el('div','tz-market-card-price');price.appendChild(el('strong','','Desde '+money(t.thresholdMinor)));
    name.id='tz-reward-tier-'+t.id+'-title';card.setAttribute('aria-labelledby',name.id);
    var message=el('p','tz-reward-tier-message'),track=el('div','tz-reward-tier-progress'),fill=el('div','tz-reward-tier-fill');message.id='tz-reward-tier-'+t.id+'-status';card.setAttribute('aria-describedby',message.id);track.setAttribute('role','progressbar');track.setAttribute('aria-label','Progreso del nivel '+t.name);track.setAttribute('aria-valuemin','0');track.setAttribute('aria-valuemax',String(t.thresholdMinor));track.appendChild(fill);copy.append(name,price,message,track);card.append(media,copy);grid.appendChild(card);items.push({tier:t,card:card,badge:badge,badgeLabel:badgeLabel,message:message,track:track,fill:fill});
   });
   products.appendChild(grid);content.appendChild(products);host.replaceChildren(box,content);
   v={kind:'category',box:box,items:items};views.set(host,v);return v;
  }
  function sideView(host){
   var v=views.get(host);if(v)return v;
   var link=el('a','tz-rewards-side-link');link.href='#market-category-rewards';link.dataset.marketJump='market-category-rewards';var mark=el('span','tz-market-nav-mark');mark.setAttribute('aria-hidden','true');var image=el('img');image.src=host.dataset.rewardPig;image.alt='';image.width=image.height=60;image.decoding='async';mark.appendChild(image);link.append(mark,el('span','','RECOMPENSAS'));host.classList.add('tz-rewards-navigation');var heading=el('h3','tz-rewards-side-title','GASTA Y GANA');host.replaceChildren(heading,link);
   v={kind:'nav',link:link};views.set(host,v);return v;
  }
  function render(){
   var s=snapshot();
   if(s.context!==context){context=s.context;selection=null;override=null;if(saved && saved.campaign===cfg.campaignId && saved.context===context)selection={tier:saved.tier,option:saved.option};else save();saved=null;}
   if(signature && s.signature!==signature)override=null;signature=s.signature;
   var amount=override!==null?override:s.currency===cfg.currency && s.amount!==null?s.amount:0;
   var expired=!!cfg.endsAt && Date.now()>=Date.parse(cfg.endsAt),q=quote(amount),tier=expired?null:q.tier;
   if(selection && (!tier || selection.tier!==tier.id || !tier.options.some(function(o){return o.id===selection.option;}))){selection=null;save();}
   renderHome();
   document.querySelectorAll('[data-thunder-rewards-cart]').forEach(function(host){var v=mount(host);
    v.amount.textContent=(override!==null?'Importe de prueba: ':'Carrito orientativo: ')+money(amount)+' '+cfg.currency;
    if(override===null && s.currency && s.currency!==cfg.currency)v.amount.textContent='Simulación en '+cfg.currency+' · carrito en '+s.currency+' (sin conversión).';
    var value=Math.min(max,Math.max(0,amount));v.fill.style.width=(value/max*100)+'%';v.track.setAttribute('aria-valuenow',String(value));v.track.setAttribute('aria-valuetext',money(amount)+' de '+money(max)+' en esta vista previa');
    v.milestones.querySelectorAll('li').forEach(function(n,i){n.classList.toggle('is-reached',!expired && amount>=tiers[i].thresholdMinor);n.classList.toggle('is-current',!!tier && tier.id===tiers[i].id);});
    v.message.textContent=expired?'La campaña de ejemplo ha finalizado.':tier?(selection?'Opción seleccionada · '+tier.name+' (vista previa).':tier.name+' disponible en la simulación. Elige una opción.'):'Tu primera recompensa empieza en '+money(tiers[0].thresholdMinor)+'.';
    v.remaining.textContent=expired?'Las recompensas de este evento están desactivadas.':q.next?'Te faltan '+money(q.next.thresholdMinor-amount)+' para '+q.next.name+'.':'Has alcanzado el último nivel de la simulación.';
    updateChoices(v,tier);v.coupon.hidden=!tier || !tier.couponPercent;v.coupon.textContent=tier && tier.couponPercent?'Además: cupón propuesto del '+tier.couponPercent+' % para otra compra · '+cfg.couponDays+' días.':'';
    host.querySelectorAll('[data-reward-demo]').forEach(function(b){b.setAttribute('aria-pressed',String(override!==null && Number(b.dataset.rewardDemo)===override));});
   });
   document.querySelectorAll('[data-thunder-rewards-context]').forEach(function(host){host.hidden=!cfg.showCatalogHint;if(host.hidden)return;
    var v=host.dataset.rewardsLayout==='banner'?bannerView(host):sideView(host),actualAmount=override!==null?override:s.currency===cfg.currency && s.amount!==null?s.amount:0,mismatch=override===null && !!s.currency && s.currency!==cfg.currency,reached=expired || mismatch?0:tiers.filter(function(t){return actualAmount>=t.thresholdMinor;}).length;
    if(v.kind==='nav'){v.link.setAttribute('aria-label','Gasta y gana · '+reached+' de '+tiers.length+' niveles alcanzados');return;}
    v.items.forEach(function(item,index){var t=item.tier,unlocked=!expired && !mismatch && actualAmount>=t.thresholdMinor,value=expired || mismatch?0:Math.min(t.thresholdMinor,Math.max(0,actualAmount));var progressing=!expired && !mismatch && index===Math.min(reached,tiers.length-1);item.card.classList.toggle('is-progressing',progressing);item.card.classList.toggle('is-inactive',!progressing);item.card.classList.toggle('is-unlocked',unlocked);item.card.classList.toggle('is-current',unlocked && index===reached-1);item.card.dataset.rewardState=expired?'expired':unlocked?'unlocked':'locked';if(item.badge.dataset.unlocked!==String(unlocked)){item.badge.dataset.unlocked=String(unlocked);item.badge.replaceChild(tierSymbol(unlocked),item.badge.firstChild);}item.badgeLabel.textContent=expired?'Inactivo':unlocked?'Alcanzado':progressing?'En progreso':'Bloqueado';item.message.textContent=expired?'Esta campaña ha finalizado.':mismatch?'Importe pendiente de validar.':unlocked?(index===reached-1?'Tu nivel actual':'Nivel superado'):'Te faltan '+money(Math.max(0,t.thresholdMinor-actualAmount));item.fill.style.width=(value/t.thresholdMinor*100)+'%';item.track.setAttribute('aria-valuenow',String(value));item.track.setAttribute('aria-valuetext',money(value)+' de '+money(t.thresholdMinor));});
   });
  }
  function schedule(){if(!frame)frame=requestAnimationFrame(function(){frame=0;render();});}
  document.addEventListener('thunder:basket-updated',schedule);document.addEventListener('thunder:guest-basket-updated',schedule);document.addEventListener('thunder:catalog-updated',schedule);
  new MutationObserver(function(records){if(records.some(function(r){return Array.from(r.addedNodes).some(function(n){return n.nodeType===1 && (n.matches('#tz-basket-state,[data-thunder-rewards-cart]') || n.querySelector('#tz-basket-state,[data-thunder-rewards-cart]'));});}))schedule();}).observe(document.body,{childList:true,subtree:true});
  document.addEventListener('visibilitychange',function(){if(!document.hidden)schedule();});
  var expiry=Date.parse(cfg.endsAt)-Date.now();if(expiry>0 && expiry<2147483647)setTimeout(schedule,expiry+20);
  window.thunderRewardsPreview={refresh:schedule};render();
 }
 if(document.readyState==='loading')document.addEventListener('DOMContentLoaded',boot,{once:true});else boot();
})();
