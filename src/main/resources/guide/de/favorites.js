// An entry belongs to a page or heading. Keep personal notes separate from the AI corpus.
;(()=>{
 const panel=$('#favorites'), library=$('#favLibrary'), list=$('#favList'), editor=$('#favEditor')
 const query=$('#favQuery'), name=$('#favName'), note=$('#favNote'), remove=$('#favDelete')
 const status=$('#favStatus'), current=document.body.dataset.topic
 const pageTitle=document.title.split(' · korTTY')[0].trim()
 const page={url:current,title:pageTitle,name:pageTitle,note:''}
 const key='kortty.guide.favorites.v1', marks=new Map()
 let items=[], editing, original, fromList=false, native=false, unavailable=false
 function element(tag,text,cls){
  const el=document.createElement(tag)
  el.textContent=text
  if(cls)el.className=cls
  return el
 }
 function refresh(){
  for(const [button,target] of marks){
   const match=items.find(f=>f.url===target.url)
   button.setAttribute('aria-pressed',String(!!match))
   button.title=match?'Favorit bearbeiten · '+match.name:'Als Favorit speichern · '+target.name
   button.setAttribute('aria-label',button.title)
  }
  const count=$('#openFavorites b')
  count.hidden=!items.length
  count.textContent=items.length
  $('#favPage').textContent=items.some(f=>f.url===current)?'Seitenfavorit bearbeiten':'+ Diese Seite speichern'
 }
 function load(raw){
  try{
   const next=JSON.parse(raw)
   if(!Array.isArray(next)||!next.every(f=>f&&['url','title','name','note'].every(k=>typeof f[k]==='string')
    &&/^[\w-]+(?:\/[\w-]+)*\.html(?:#[^\s#]+)?$/.test(f.url)))throw Error()
   items=next
   unavailable=false
  }catch{items=[];unavailable=true}
  refresh()
 }
 panel.addEventListener('korttyfavoritesready',()=>{
  native=true
  const previous=JSON.stringify(items)
  load(panel.dataset.items)
  if(panel.open&&!editor.hidden&&JSON.stringify(items.find(f=>f.url===editing.url))!==original){
   status.textContent='Dieser Favorit wurde auf einem anderen Gerät geändert. Speichern übernimmt deine Fassung.'
  }
  $('#favPage').hidden=unavailable
  $('#favUnlock').hidden=panel.dataset.error!=='locked'
  $('#favSync').hidden=unavailable
  $('#favPrivacy').textContent='Im Profil verschlüsselt · Abgleich über einen privaten Ordner mit demselben persönlichen Master-Passwort.'
  if(panel.open&&editor.hidden){
   if(previous!==JSON.stringify(items)||unavailable)draw()
   if(!unavailable)status.textContent=''
  }
  panel.removeAttribute('data-items')
 })
 $('#favUnlock').onclick=()=>panel.dispatchEvent(new Event('korttyunlockfavorites'))
 $('#favSync').onclick=()=>panel.dispatchEvent(new Event('korttysyncfavorites'))
 $('#favStop').onclick=()=>panel.dispatchEvent(new Event('korttystopsync'))
 panel.addEventListener('korttysyncresult',()=>{
  const enabled=panel.dataset.enabled==='true', state=panel.dataset.sync
  $('#favSync').textContent=enabled?'Ordner ändern …':'Sync einrichten …'
  $('#favStop').hidden=unavailable||!enabled
  $('#favPrivacy').textContent=enabled?'Im Profil verschlüsselt · Automatischer Abgleich nach Änderungen und jede Minute.':
   'Im Profil verschlüsselt · Wähle auf jedem Gerät einmal denselben privaten Sync-Ordner. Verwende dasselbe persönliche Master-Passwort.'
  const line=$('#favAuto')
  line.hidden=unavailable||state==='off'
  line.textContent=({
   busy:'Abgleich läuft …',
   settings:'Ordner konnte nicht gespeichert oder gelesen werden. Bitte wähle einen anderen Ordner.',
   password:'Für den Abgleich ist ein persönliches Master-Passwort nötig.',
   retry:'Abgleich ausstehend · Ordner und Master-Passwort prüfen. Nächster Versuch in einer Minute.'
  })[state]||('Zuletzt synchronisiert um '+state+' Uhr')
 })
 if(location.protocol!=='jar:'){
  try{load(localStorage.getItem(key)||'[]')}catch{unavailable=true}
  window.addEventListener('storage',e=>{
   if(!native&&(e.key===key||e.key===null)){load(e.newValue||'[]');if(panel.open&&!editor.hidden)status.textContent='Einträge wurden in einem anderen Fenster geändert.'
    if(panel.open&&editor.hidden)showList()}
  })
 }else unavailable=true
 function save(next){
  try{
   if(unavailable)throw Error()
   const raw=JSON.stringify(next)
   if(native){
    panel.dataset.items=raw
    delete panel.dataset.result
    panel.dispatchEvent(new Event('korttysavefavorites'))
    delete panel.dataset.items
    if(panel.dataset.result==='changed'){
     status.textContent='Favoriten wurden in einem anderen Fenster geändert. Bitte öffne die Seite erneut.'
     return
    }
    if(panel.dataset.result!=='ok')throw Error()
   }else localStorage.setItem(key,raw)
   items=next
   refresh()
   if(fromList)showList()
   else panel.close()
  }catch{status.textContent='Speichern nicht möglich. Prüfe den lokalen Speicher und versuche es erneut.'}
 }
 function filtered(q){
  const terms=norm(q).trim().split(/\s+/)
  return items.filter(f=>{
   const text=norm([f.name,f.title,f.note].join(' '))
   return terms.every(t=>text.includes(t))
  })
 }
 function link(f,close){
  const a=element('a',f.name,'favLink')
  a.href=root+f.url
  a.append(element('span',f.title,'favPath'))
  if(f.note)a.append(element('span',f.note,'favExcerpt'))
  a.onclick=()=>{
   close()
   if(f.url.split('#')[0]===current){
    const id=f.url.split('#')[1]
    if(id)document.getElementById(id)?.scrollIntoView()
    else document.querySelector('.guideScroll').scrollTop=0
   }
  }
  return a
 }
 window.searchFavorites=(q,container)=>{
  const hits=filtered(q).slice(0,5)
  if(hits.length){
   container.append(element('small','Favoriten','favLabel'))
   for(const f of hits)container.append(link(f,()=>modal.close()))
   if(find(q).length)container.append(element('small','Handbuch','favLabel'))
  }
  return hits.length
 }
 function draw(){
  list.replaceChildren()
  const hits=filtered(query.value)
  if(unavailable)return
  if(!hits.length)list.append(element('p',items.length?'Keine passenden Favoriten.':'Noch keine Favoriten. Klicke neben einer Überschrift auf den Stern, um einen Abschnitt zu speichern.'))
  for(const f of hits){
   const row=element('div','','favRow')
   const edit=element('button','Bearbeiten')
   edit.setAttribute('aria-label','Bearbeiten · '+f.name)
   edit.onclick=()=>openEditor(f,true)
   row.append(link(f,()=>panel.close()),edit)
   list.append(row)
  }
 }
 function showList(){
  editor.hidden=true
  library.hidden=false
  $('#favTitle').textContent='Favoriten'
  status.textContent=unavailable?(panel.dataset.error==='locked'?'Entsperre den Tresor unter Favoriten.':(native?'Favoriten konnten nicht geladen werden.':'Der lokale Browserspeicher ist nicht verfügbar. Prüfe die Website-Einstellungen.')):''
  draw()
  if(!panel.open)panel.showModal()
  query.focus()
 }
 function openEditor(target,back){
  if(unavailable){showList();return}
  fromList=back
  const stored=items.find(f=>f.url===target.url)
  original=JSON.stringify(stored)
  editing=stored||target
  library.hidden=true
  editor.hidden=false
  $('#favTitle').textContent=stored?'Favorit bearbeiten':'Favorit speichern'
  $('#favSource').textContent=editing.title
  name.value=editing.name
  note.value=editing.note
  remove.hidden=!stored
  remove.textContent='Entfernen'
  status.textContent=unavailable?(panel.dataset.error==='locked'?'Entsperre den Tresor unter Favoriten.':(native?'Favoriten konnten nicht geladen werden.':'Der lokale Browserspeicher ist nicht verfügbar. Prüfe die Website-Einstellungen.')):''
  if(!panel.open)panel.showModal()
  name.focus()
  name.select()
 }
 $('#openFavorites').onclick=()=>{query.value='';showList()}
 $('#favPage').onclick=()=>openEditor(page,true)
 $('#favClose').onclick=()=>panel.close()
 $('#favCancel').onclick=()=>fromList?showList():panel.close()
 query.oninput=draw
 query.onkeydown=e=>{if(e.key==='Enter')list.querySelector('a')?.click()}
 editor.onsubmit=e=>{
  e.preventDefault()
  if(!name.value.trim()){status.textContent='Bitte gib einen Namen ein.';name.focus();return}
  const item={...editing,name:name.value.trim(),note:note.value.trim()}
  save([item,...items.filter(f=>f.url!==editing.url)])
 }
 remove.onclick=()=>{
  if(remove.textContent==='Entfernen'){remove.textContent='Wirklich entfernen?';return}
  save(items.filter(f=>f.url!==editing.url))
 }
 for(const h of $$('article :is(h1,h2,h3,h4,h5,h6)[id]')){
  const copy=h.cloneNode(true)
  copy.querySelector('.headerlink')?.remove()
  const label=copy.textContent.trim()
  const target=h.tagName==='H1'?page:{url:current+'#'+h.id,title:pageTitle+' › '+label,name:label.slice(0,160),note:''}
  const b=element('button','','favMark')
  icon(b,'star')
  b.onclick=()=>openEditor(target,false)
  marks.set(b,target)
  h.insertBefore(b,h.querySelector('.headerlink'))
 }
 refresh()
})()
