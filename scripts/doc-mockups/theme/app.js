const $=s=>document.querySelector(s), $$=s=>[...document.querySelectorAll(s)]
const root=document.body.dataset.root
const paths={
star:'M12 2.5l2.96 6 6.62.96-4.79 4.67 1.13 6.59L12 17.6l-5.92 3.12 1.13-6.59-4.79-4.67 6.62-.96Z',
terminal:'M4 5l7 7-7 7M13 19h8',menu:'M3 5h18M3 12h18M3 19h18',close:'M5 5l14 14M19 5L5 19',
arrow:'M4 12h16m-7-7 7 7-7 7',sun:'M17 12a5 5 0 1 1-10 0 5 5 0 1 1 10 0M12 2v2m0 16v2M2 12h2m16 0h2M5 5l1 1m12 12 1 1M5 19l1-1M18 6l1-1',
moon:'M20 15A9 9 0 0 1 9 3a9 9 0 1 0 11 12Z',
github:'M9 22v-4c-4 1-4-2-6-2m12 6v-4q0-2-1-2c7-1 8-7 5-10q.5-2 0-4l-4 2Q12 3 9 4L5 2q-.5 2 0 4c-3 3-2 9 5 10q-1 0-1 2',
pause:'M8 5v14m8-14v14',play:'M6 4l13 8-13 8Z',
spark:'M10 3Q9 11 2 12q7 1 8 9 1-8 8-9-7-1-8-9ZM19 2v6m-3-3h6m-3 12v4m-2-2h4',
folder:'M2 6q0-2 2-2h5l3 3h8q2 0 2 2v9q0 2-2 2H4q-2 0-2-2ZM2 10h20',
search:'M17 10a7 7 0 1 1-14 0 7 7 0 1 1 14 0m-2 5 6 6',
rocket:'M7 13Q11 2 22 2q0 11-11 15ZM8 10H2l4-4h5m3 10v6l4-4v-5M6 16q-4 0-4 6 6 0 6-4M17 8a1 1 0 1 1-2 0 1 1 0 1 1 2 0',
key:'M2 5h20v14H2ZM6 9h.1m3.9 0h.1m3.9 0h.1m3.9 0h.1M6 12h.1m3.9 0h.1m3.9 0h.1m3.9 0h.1M8 15h8',
settings:'M3 6h5m4 0h9M3 12h11m4 0h3M3 18h3m4 0h11M8 4h4v4H8Zm6 6h4v4h-4Zm-8 6h4v4H6Z'}
function icon(el,name){el.innerHTML='<svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="'+paths[name]+'"/></svg>'}
$$('[data-i]').forEach(e=>icon(e,e.dataset.i))
const doc=document.documentElement
function theme(){icon($('#mode'),doc.dataset.mode==='light'?'moon':'sun')}
theme()
$('#mode').onclick=()=>{doc.dataset.mode=doc.dataset.mode==='light'?'dark':'light';theme();try{localStorage.mode=doc.dataset.mode}catch{}}
$('#menu')?.addEventListener('click',()=>$('aside').classList.toggle('show'))
$$('.tabbed-set').forEach(t=>t.querySelectorAll('.tabbed-block').forEach((b,i)=>b.dataset.label=t.querySelectorAll('label')[i]?.textContent||''))
if($('aside .current'))$('aside').scrollTop=$('aside .current').offsetTop-160
const modal=$('dialog'), input=$('input[aria-label="Suchanfrage"]'), results=$('#results')
const norm=s=>s.toLowerCase().normalize('NFD').replace(/\p{M}/gu,'').replace(/ß/g,'ss')
const docs=window.guide.map(([title,h,url,text])=>({title,h,url,text,a:norm(title),b:norm(h),c:norm(text)}))
function find(q){
 let terms=norm(q).split(/[^\p{L}\d]+/u).filter(w=>w.length>1&&!('wie ich ein eine einen mit die der und das wo kann man in im von ist auf fur zu zur meine per den dem mir wird'.split(' ').includes(w)))
 if(!terms.length)return []
 const synonyms={verbinden:'schnellverbindung',verbindung:'schnellverbindung',verbinde:'schnellverbindung',dateien:'sftp',hochladen:'upload',ubertragen:'ubertrag',installiere:'installation',installieren:'installation',shortcuts:'tastaturkurzel',tastenkurzel:'tastaturkurzel',schlussel:'schlussel',einstellen:'einstellungen',offne:'offnen'}
 terms=terms.map(w=>synonyms[w]||w)
 let ranked=[]
 for(let d of docs){
  let score=0,found=0
  for(let w of terms){
   let s=(d.b===w?25:d.b.includes(w)?10:0)+(d.a===w?12:d.a.includes(w)?5:0)+(d.c.includes(w)?3:0)
   if(s)found++
   score+=s
  }
  if(!found)continue
  if(d.url.includes('release-notes')&&!q.includes('Release'))score*=.25
  if(d.url.startsWith('features/'))score+=2
  if(d.b==='schnellverbindung'&&terms.includes('ssh'))score+=8
  if(d.url.startsWith('reference/keyboard-shortcuts')&&terms.includes('tastaturkurzel'))score+=25;let pos=Math.max(0,d.c.indexOf(terms[0])-65)
  ranked.push({...d,score:score*found/terms.length,pos})
 }
 return ranked.sort((a,b)=>b.score-a.score).slice(0,8)
}
function add(tag,t){let e=document.createElement(tag);e.textContent=t;results.append(e);return e}
function openSearch(q=''){modal.showModal();input.value=q;input.focus();render()}
function render(){
 results.replaceChildren();results.scrollTop=0
 let q=input.value.trim();$('#askAI').disabled=!q
 if(!q){
  for(let s of ['Wie verbinde ich mich per SSH?','Wie öffne ich den SFTP-Manager?','Wie installiere ich korTTY?','KI-Assistent'])add('button','↗  '+s).onclick=()=>openSearch(s)
  return []
 }
 let saved=window.searchFavorites?.(q,results)||0
 let hits=find(q)
 if(!hits.length&&!saved)add('p','Keine Fundstelle. Versuche ein anderes Stichwort.')
 for(let d of hits){
  let a=add('a',d.title+(d.h&&d.h!==d.title?'  ›  '+d.h:''))
  a.href=root+d.url
  let span=document.createElement('span')
  span.textContent=(d.pos?'… ':'')+d.text.slice(d.pos,d.pos+165)+(d.text.length>d.pos+165?'…':'')
  a.append(span)
  a.onclick=()=>modal.close()
 }
 return hits
}
$$('[data-search]').forEach(b=>b.onclick=()=>openSearch())
$$('[data-term]').forEach(b=>b.onclick=()=>openSearch(b.dataset.term))
input.oninput=render
$('dialog form button').onclick=()=>modal.close()
document.addEventListener('keydown',e=>{
 if((e.metaKey||e.ctrlKey)&&e.key.toLowerCase()==='k'){e.preventDefault();if(!document.querySelector('dialog[open]'))openSearch()}
 if(modal.open&&e.key==='ArrowDown'){e.preventDefault();(document.activeElement.nextElementSibling?.matches('#results a')?document.activeElement.nextElementSibling:$('#results a'))?.focus()}
})
$('dialog form').onsubmit=e=>{e.preventDefault();$('#results a')?.click()}
$('#hint').textContent='Lokale Suche · Enter öffnet den ersten Treffer'
// Public sites have no access to the user's korTTY profile or AI services.
if(location.protocol==='https:' || location.protocol==='http:'){
 $('#askAI').style.display='none'
 $('.aiSuffix')?.remove()
 const quick=$('.toc [data-search]')
 if(quick){quick.textContent='Doku durchsuchen'}
}
$('#askAI').onclick=()=>{
 if($('#askAI').dataset.native==='yes' && input.value.trim()){
  const button=$('#askAI')
  button.dataset.question=input.value.trim()
  modal.close()
  button.dispatchEvent(new Event('korttydraft'))
  button.removeAttribute('data-question')
  return
 }
 const hits=render().slice(0,4)
 if(!hits.length){
  input.focus()
  if(!input.value.trim())input.placeholder='Stelle zuerst deine Frage …'
  return
 }
 const p=document.createElement('p');results.prepend(p)
 p.textContent='Aus dem Handbuch\n\n'+hits[0].text.slice(0,480)+(hits[0].text.length>480?'…':'')+'\n\nDie KI-Suche ist in korTTY mit aktiviertem KI-Profil verfügbar.'
}
// Use the actual article width (sidebar, WebView zoom, nested blocks), not the window width.
;(()=>{
 // Add discretionary breaks to paths and identifiers without changing copied text.
 function breakHints(cell){
  const iter=document.createTreeWalker(cell,NodeFilter.SHOW_TEXT)
  const texts=[]
  for(let n=iter.nextNode();n;n=iter.nextNode())if(/\S{16}/.test(n.data))texts.push(n)
  for(const node of texts){
   const parts=node.data.replace(/\S{16,}/g,token=>token
    .replace(/([a-z0-9])([A-Z])/g,'$1\u0000$2')
    .replace(/([/\\._:=,])/g,'$1\u0000')).split('\u0000')
   if(parts.length<2)continue
   const fragment=document.createDocumentFragment()
   parts.forEach((text,i)=>{
    if(i)fragment.append(document.createElement('wbr'))
    fragment.append(text)
   })
   node.replaceWith(fragment)
  }
 }
 const tables=$$('article table').map(table=>{
  const box=document.createElement('div')
  box.className='guideTable'
  table.before(box)
  box.append(table)
  const headers=Array.from(table.tHead?.rows[0]?.cells||[])
  if(!headers.length||table.querySelector('[colspan],[rowspan]'))return null
  headers.forEach(h=>h.scope='col')
  if(headers.length===2)table.classList.add('pair')
  for(const row of table.tBodies[0].rows){
   Array.from(row.cells).forEach((cell,i)=>{
    breakHints(cell)
    cell.dataset.column=headers[i]?.textContent.trim()||''
   })
  }
  return {table,box,count:headers.length}
 }).filter(Boolean)
 if(!tables.length)return
 function layout(){
  // Batch reads and writes to avoid a separate layout pass per row.
  for(const {table} of tables)table.classList.remove('stacked')
  const compact=tables.filter(({table,box,count})=>
   box.clientWidth<(count===2?440:count*148)||box.scrollWidth>box.clientWidth||table.offsetWidth>box.clientWidth)
  for(const {table} of compact)table.classList.add('stacked')
 }
 layout()
 let frame=0
 function queue(){
  cancelAnimationFrame(frame)
  frame=requestAnimationFrame(layout)
 }
 window.addEventListener('resize',queue)
 if(document.fonts)document.fonts.ready.then(queue)
 if(window.ResizeObserver){
  const widths=new WeakMap()
  const observer=new ResizeObserver(entries=>{
   for(const {target,contentRect} of entries){
    if(widths.get(target)!==contentRect.width){widths.set(target,contentRect.width);queue()}
   }
  })
  for(const {box} of tables)observer.observe(box)
 }
})()
