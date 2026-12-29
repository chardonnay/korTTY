function replica(id,step,root=""){
 const [,sequence,states]=window.korScenes?.[id] || window.korScene
 const [key,,[x,y,w,h]]=sequence[step]
 const [vw,vh,svg]=states[key]
 let s=svg.replaceAll('__ui__',root+'assets/ui')
 s+='<rect x="'+(x-3)+'" y="'+(y-3)+'" width="'+(w+6)+'" height="'+(h+6)+'" rx="5" fill="none" stroke="#45baff" stroke-width="2.6" class="k-focus"/>'
 s+='<g transform="translate('+(x+w*.74)+' '+(y+h*.67)+')"><path class="k-mouse" d="M0 0 L1 27 L8 21 L13 32 L19 29 L14 18 L23 18 Z" fill="white" stroke="#111" stroke-width="2"/></g>'
 return '<svg viewBox="0 0 '+vw+' '+vh+'" font-family="Segoe UI,Arial,sans-serif" xmlns="http://www.w3.org/2000/svg" aria-hidden="true">'+s+'</svg>'
}

const flows=window.korFlows
;(()=>{
 const script=document.currentScript
 const root=script.dataset.root || document.body.dataset.root
 const topic=script.dataset.topic || document.body.dataset.topic
 const $=s=>document.querySelector(s), $$=s=>[...document.querySelectorAll(s)]
 const german=document.documentElement.lang==='de'
 const label=(de,en)=>german?de:en
 const list=$('#walk-list')
 if(list){
  for(const [name,[title]] of Object.entries(flows)){
   const a=document.createElement('a')
   a.href=root+(name.includes('/')?name:'features/'+name)+'.html#demo'
   a.textContent=title
   list.append(a)
  }
  $('#count').textContent=Object.keys(flows).length
 }
 const home=!!$('.showcase')
 let id=home?'connections':topic.replace(/^features\//,'').replace(/\.html$/,'')
 if(!flows[id])return
 const panel=document.createElement('section')
 panel.id='demo'
 panel.lang=german?'de':'en'
 panel.innerHTML='<div class="frame"><button class="canvas" aria-label="'+label('Ansicht vergrößern','Enlarge view')+'"></button></div><div class="transport"><button class="toggle"></button><button class="back" aria-label="'+label('Voriger Schritt','Previous step')+'">‹</button><div class="story"></div><button class="forward" aria-label="'+label('Nächster Schritt','Next step')+'">›</button><button class="full" aria-label="'+label('Vergrößern','Zoom in')+'">⛶</button></div>'
 const host=home?$('.showcase'):document.createElement('div')
 if(!home){
  const title=$('article h1')
  if(title)title.after(host)
  else $('article').prepend(host)
 }
 host.append(panel)
 const big=document.createElement('dialog')
 big.className='bigmock'
 big.lang=panel.lang
 document.body.append(big)
 const el=n=>panel.querySelector('.'+n)
 const tabs=$$('.tabs button')
 let step=0,running=!matchMedia('(prefers-reduced-motion: reduce)').matches,timer
 big.id='guide-mock-viewer'
 big.setAttribute('aria-label',label('Simulation vergrößern','Enlarge walkthrough'))
 const controls=document.createElement('div')
 controls.className='mockZoom'
 controls.innerHTML='<button class="mockMinus" aria-label="'+label('Verkleinern','Zoom out')+'">−</button><button class="mockFit" title="'+label('Einpassen','Fit')+'">100 % · '+label('Einpassen','Fit')+'</button><button class="mockPlus" aria-label="'+label('Vergrößern','Zoom in')+'">+</button><button class="mockClose" aria-label="'+label('Schließen','Close')+'">×</button>'
 big.append(controls)
 const [minus,fit,plus,close]=controls.querySelectorAll('button')
 let zoom=1,cx=.5,cy=.5,drag,moved=false,origin,sceneWidth,sceneHeight
 const clamp=(n,min,max)=>Math.min(max,Math.max(min,n))
 function layout(){
  // Bound the WebKit surface independently of SVG magnification.
  const scale=Math.max(1,Number(big.dataset.scale)||1)
  panel.style.maxWidth=1350/scale+'px'
  if(!big.open)return
  const maxH=Math.min(innerHeight*.94,1050/scale)
  const maxW=Math.min(innerWidth*.96,1350/scale)
  const ratio=sceneWidth/sceneHeight
  const w=Math.min(maxW,Math.max(300,(maxH-105)*ratio+2))
  big.style.width=w+'px'
  const reserved=controls.offsetHeight+el('transport').offsetHeight+2
  el('frame').style.height=Math.max(1,Math.min(maxH-reserved,(w-2)/ratio))+'px'
 }
 function view(value,x=.5,y=.5){
  const next=clamp(value,1,8)
  if(next>1&&running){running=false;toggle()}
  const edge=.5/next
  cx=clamp(cx+(x-.5)*(1/zoom-1/next),edge,1-edge)
  cy=clamp(cy+(y-.5)*(1/zoom-1/next),edge,1-edge)
  zoom=next
  el('canvas').firstChild.setAttribute('viewBox',[(cx-edge)*sceneWidth,(cy-edge)*sceneHeight,sceneWidth/zoom,sceneHeight/zoom].join(' '))
  minus.disabled=zoom===1
  plus.disabled=zoom===8
  fit.textContent=Math.round(zoom*100)+' % · '+label('Einpassen','Fit')
  el('canvas').classList.toggle('pannable',zoom>1)
 }
 minus.onclick=()=>view(zoom/1.35)
 plus.onclick=()=>view(zoom*1.35)
 fit.onclick=()=>view(1)
 close.onclick=()=>big.close()
 big.onkeydown=e=>{
  if(e.ctrlKey||e.altKey||e.metaKey)return
  if(e.key==='Escape')big.close()
  else if(e.key==='+'||e.key==='=')plus.click()
  else if(e.key==='-')minus.click()
  else if(e.key==='0')fit.click()
  else return
  e.preventDefault()
 }
 window.addEventListener('resize',layout)
 new MutationObserver(layout).observe(big,{attributes:true,attributeFilter:['data-scale']})
 const canvas=el('canvas')
 canvas.addEventListener('wheel',e=>{
  if(!big.open)return
  e.preventDefault()
  const box=canvas.getBoundingClientRect()
  view(zoom*(e.deltaY<0?1.18:1/1.18),(e.clientX-box.left)/box.width,(e.clientY-box.top)/box.height)
 },{passive:false})
 function start(e){
  moved=false
  if(!big.open||zoom===1||e.button!==0)return
  drag={x:e.clientX,y:e.clientY,cx,cy}
  if(e.pointerId!=null&&canvas.setPointerCapture)canvas.setPointerCapture(e.pointerId)
 }
 function move(e){
  if(!drag)return
  const dx=e.clientX-drag.x,dy=e.clientY-drag.y
  if(Math.abs(dx)+Math.abs(dy)<4&&!moved)return
  moved=true
  cx=drag.cx-dx/(canvas.clientWidth*zoom)
  cy=drag.cy-dy/(canvas.clientHeight*zoom)
  view(zoom)
 }
 function end(){drag=null}
 if(window.PointerEvent){
  canvas.onpointerdown=start
  canvas.onpointermove=move
  canvas.onpointerup=canvas.onpointercancel=canvas.onlostpointercapture=end
 }else{
  canvas.onmousedown=start
  window.addEventListener('mousemove',move)
  window.addEventListener('mouseup',end)
 }
 function enlarge(){
  if(big.open){big.close();return}
  origin=document.activeElement
  document.documentElement.classList.add('diagramOpen')
  big.append(panel)
  big.showModal()
  el('canvas').setAttribute('aria-label',label('Zum nächsten Schritt','Next step'))
  layout()
  view(1)
  el('toggle').focus({preventScroll:true})
 }
 big.onclose=()=>{
  if(big.open)return
  end()
  view(1)
  el('frame').style.removeProperty('height')
  host.append(panel)
  document.documentElement.classList.remove('diagramOpen')
  canvas.setAttribute('aria-label',label('Ansicht vergrößern','Enlarge view'))
  ;(panel.contains(origin)?origin:el('full')).focus({preventScroll:true})
 }
 big.onclick=e=>{if(e.target===big)big.close()}
 el('full').onclick=enlarge
 canvas.onclick=e=>{
  if(moved&&e.detail){moved=false;return}
  if(big.open)show(step+1,false)
  else enlarge()
 }

 function toggle(){
  clearTimeout(timer)
  panel.classList.toggle('still',!running)
  el('toggle').textContent=running?'Ⅱ':'▶'
  el('toggle').setAttribute('aria-label',running?'Pause':label('Abspielen','Play'))
  if(running)timer=setTimeout(()=>show(step+1,true),5200)
 }
 function show(i,auto){
  running=auto
  step=(i+3)%3
  const flow=flows[id]
  panel.setAttribute('aria-label',flow[0]+label(' – Simulation',' – Walkthrough'))
  const point=()=>el('canvas').querySelector('.k-mouse')?.parentNode.transform.baseVal.getItem(0).matrix
  const last=point()
  el('canvas').innerHTML=replica(id,step,root)
  const now=point()
  if(now && last){
   panel.style.setProperty('--dx',(last.e-now.e)+'px')
   panel.style.setProperty('--dy',(last.f-now.f)+'px')
  }
  const vb=el('canvas').firstChild.viewBox.baseVal
  const ratio=id==='getting-started/installation'?1.12:vb.width/vb.height
  panel.style.setProperty('--aspect',String(ratio))
  sceneWidth=vb.width
  sceneHeight=vb.height
  panel.classList.toggle('original',!!window.korScene)
  el('story').textContent=(step+1)+'/3   '+flow[step+1]
  if(big.open){end();view(1);layout()}
  toggle()
 }
 el('toggle').onclick=()=>{running=!running;toggle()}
 el('back').onclick=()=>show(step-1,false)
 el('forward').onclick=()=>show(step+1,false)
 panel.onkeydown=e=>{
  if(e.key==='ArrowRight')show(step+1,false)
  if(e.key==='ArrowLeft')show(step-1,false)
 }
 tabs.forEach((b,j)=>b.onclick=()=>{
  tabs.forEach(t=>t.setAttribute('aria-pressed',String(t===b)))
  id=['connections','sftp','ai-assistant'][j]
  show(0,running)
 })
 if(home)tabs[0].setAttribute('aria-pressed','true')
 show(0,running)
})()
