/* Maqueta visual únicamente. 'off' oculta el programa. No hay entrega ni cupones reales. */
window.thunderRewardsConfig={
 mode:'preview',
 campaignId:'gasta-y-gana-visual-2026',
 currency:'USD',
 endsAt:null,
 couponDays:30,
 showHome:true,
 showCatalogHint:true,
 demoAmountsMinor:[0,999,1999,3499,4999],
 tiers:[
  {id:'bronze',name:'Bronce',thresholdMinor:999,couponPercent:0,options:[
   {id:'keys',name:'Llave de evento',quantity:1,icon:'key'},
   {id:'essences',name:'Esencias de evento',quantity:32,icon:'spark'}
  ]},
  {id:'silver',name:'Plata',thresholdMinor:1999,couponPercent:5,options:[
   {id:'keys',name:'Llaves de evento',quantity:2,icon:'key'},
   {id:'essences',name:'Esencias de evento',quantity:128,icon:'spark'}
  ]},
  {id:'gold',name:'Oro',thresholdMinor:3499,couponPercent:10,options:[
   {id:'keys',name:'Llaves de evento',quantity:4,icon:'key'},
   {id:'essences',name:'Esencias de evento',quantity:256,icon:'spark'}
  ]},
  // Diamante: nivel confirmado; completar sus recompensas cuando se definan.
  {id:'diamond',name:'Diamante',thresholdMinor:4999,couponPercent:0,options:[
   {id:'pending',name:'Recompensa por definir',quantity:1,icon:'spark'}
  ]}
 ],
 text:{
  title:'Recompensas de tu compra',
  homeTitle:'Tus compras tienen recompensa',
  homeDescription:'Descubre la propuesta de premios adicionales según el importe de tu carrito.',
  preview:'Vista previa',
  notice:'Solo visual: no entrega premios ni genera cupones.',
  conditions:'Cada pedido es independiente. Solo corresponde el nivel más alto, sin acumular los anteriores. Los importes elegibles, impuestos, descuentos y exclusiones se validarán antes de activar el programa.'
 }
};
