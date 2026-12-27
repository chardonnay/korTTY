(() => {
 const images = [...document.querySelectorAll('article img[src*="diagrams/"]')]
 if(!images.length)return
 function recolor(){
  const light=document.documentElement.dataset.mode==='light'
  for(const img of images){
   if(!img.dataset.dark)img.dataset.dark=img.getAttribute('src')
   const path=img.dataset.dark
   img.setAttribute('src',light?path.replace('diagrams/','diagrams/light/'):path)
  }
 }
 recolor()
 new MutationObserver(recolor).observe(document.documentElement,{attributes:true,attributeFilter:['data-mode']})
 const layer=document.createElement('dialog')
 layer.className='viewer'
 layer.id='guide-diagram-viewer'
 layer.setAttribute('aria-label','Diagramm vergrößern')
 layer.innerHTML='<div class="tools"><button aria-label="Verkleinern">−</button><button title="Einpassen"></button><button aria-label="Vergrößern">+</button><button aria-label="Diagramm schließen">×</button></div><div class="paper" tabindex="0"><img draggable="false"></div>'
 document.body.append(layer)
 const [minus,fit,plus,close]=layer.querySelectorAll('button')
 const paper=layer.querySelector('.paper'), pic=paper.firstChild
 let zoom=1, drag, origin, scrollY, width=0, height=0, left=0, top=0
 const clamp=(n,lo,hi)=>Math.max(lo,Math.min(n,hi))
 function position(x,y){
  const dx=paper.clientWidth-width, dy=paper.clientHeight-height
  left=dx>=0?dx/2:clamp(x,dx,0)
  top=dy>=0?dy/2:clamp(y,dy,0)
  pic.style.left=left+'px'
  pic.style.top=top+'px'
 }
 function scale(n,x=paper.clientWidth/2,y=paper.clientHeight/2){
  if(!layer.open||!pic.naturalWidth||!pic.naturalHeight)return
  const fx=width?(x-left)/width:.5, fy=height?(y-top)/height:.5
  zoom=clamp(n,1,8)
  const ratio=pic.naturalWidth/pic.naturalHeight
  width=Math.max(1,Math.min(paper.clientWidth-16,(paper.clientHeight-16)*ratio))*zoom
  height=width/ratio
  pic.style.width=width+'px'
  pic.style.height=height+'px'
  position(x-fx*width,y-fy*height)
  fit.textContent=Math.round(zoom*100)+' % · Einpassen'
  minus.disabled=zoom<=1
  plus.disabled=zoom>=8
 }
 function finish(){
  if(layer.open)return
  drag=null
  document.documentElement.classList.remove('diagramOpen')
  if(origin){
   origin.focus({preventScroll:true})
   document.querySelector('.guideScroll').scrollTop=scrollY
   origin=null
  }
 }
 function dismiss(){
  layer.close()
  finish()
 }
 layer.onclose=finish
 layer.oncancel=e=>{e.preventDefault();dismiss()}

 for(const img of images){
  const hint=document.createElement('button')
  hint.className='expand'
  hint.textContent='⤢  Diagramm vergrößern'
  hint.onclick=()=>img.click()
  img.after(hint)
  img.tabIndex=0
  img.setAttribute('role','button')
  img.title='Diagramm vergrößern'
  img.setAttribute('aria-label',(img.alt||'Diagramm')+' vergrößern')
  img.onclick=e=>{
   e.preventDefault()
   if(layer.open)return
   origin=img
   scrollY=document.querySelector('.guideScroll').scrollTop
   document.documentElement.classList.add('diagramOpen')
   width=height=0
   pic.alt=img.alt
   pic.onload=()=>scale(1)
   layer.showModal()
   pic.src=img.src
   if(pic.complete&&pic.naturalWidth)scale(1)
   paper.focus({preventScroll:true})
  }
  img.onkeydown=e=>{if(['Enter',' '].includes(e.key)){e.preventDefault();img.click()}}
 }
 minus.onclick=()=>scale(zoom/1.35)
 plus.onclick=()=>scale(zoom*1.35)
 fit.onclick=()=>scale(1)
 close.onclick=dismiss
 layer.onclick=e=>{if(e.target===layer)dismiss()}
 layer.onkeydown=e=>{
  if(e.ctrlKey||e.metaKey||e.altKey)return
  switch(e.key){
   case '+':case '=':plus.click();break
   case '-':minus.click();break
   case '0':fit.click();break
   case 'Escape':dismiss();break
   case 'ArrowLeft':position(left+60,top);break
   case 'ArrowRight':position(left-60,top);break
   case 'ArrowUp':position(left,top+60);break
   case 'ArrowDown':position(left,top-60);break
   default:return
  }
  e.preventDefault()
  e.stopPropagation()
 }
 paper.addEventListener('wheel',e=>{
  e.preventDefault()
  const r=paper.getBoundingClientRect()
  scale(zoom*(e.deltaY<0?1.18:1/1.18),e.clientX-r.left,e.clientY-r.top)
 },{passive:false})
 function start(e){
  if(e.button!==0)return
  drag={x:e.clientX,y:e.clientY,left,top,id:e.pointerId}
  if(e.pointerId!=null&&paper.setPointerCapture)paper.setPointerCapture(e.pointerId)
 }
 function move(e){
  if(!drag||drag.id!==e.pointerId)return
  position(drag.left+e.clientX-drag.x,drag.top+e.clientY-drag.y)
 }
 function end(e){
  if(!drag||drag.id!==e.pointerId)return
  if(Math.hypot(e.clientX-drag.x,e.clientY-drag.y)<4){
   const r=paper.getBoundingClientRect()
   scale(zoom>=8?1:zoom*1.5,e.clientX-r.left,e.clientY-r.top)
  }
  drag=null
 }
 if(window.PointerEvent){
  paper.onpointerdown=start
  paper.onpointermove=move
  paper.onpointerup=end
  paper.onpointercancel=paper.onlostpointercapture=()=>drag=null
 }else{
  paper.onmousedown=start
  window.addEventListener('mousemove',move)
  window.addEventListener('mouseup',end)
 }
 function resize(){drag=null;scale(zoom)}
 window.addEventListener('resize',resize)
 if(window.ResizeObserver)new ResizeObserver(resize).observe(paper)
})()
