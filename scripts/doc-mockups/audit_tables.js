(()=>{
 const tables=[...document.querySelectorAll('article table')],issues=[],range=document.createRange()
 let cells=0
 tables.forEach((t,i)=>{
  const stacked=t.classList.contains('stacked')
  const box=t.parentElement
  if(!box.classList.contains('guideTable')||box.scrollWidth>box.clientWidth+1)issues.push([i,'table',box.clientWidth,box.scrollWidth])
  for(const c of t.querySelectorAll(stacked?'td':'th,td')){
   cells++
   if(c.scrollWidth>c.clientWidth+2||!c.clientWidth)issues.push([i,'cell',c.textContent.slice(0,35),c.clientWidth,c.scrollWidth])
   const iter=document.createTreeWalker(c,NodeFilter.SHOW_TEXT)
   let n
   while(n=iter.nextNode()){
    const re=/[A-Za-zÄÖÜäöüß]{4,}/g
    let m
    while(m=re.exec(n.data)){
     range.setStart(n,m.index);range.setEnd(n,m.index+m[0].length)
     const rects=Array.from(range.getClientRects()).filter(r=>r.width>1)
     if(rects.length>1&&rects[rects.length-1].top>rects[0].top+5)issues.push([i,'split',m[0],c.clientWidth])
    }
   }
  }
 })
 return JSON.stringify({tables:tables.length,stacked:tables.filter(t=>t.classList.contains('stacked')).length,cells,issues})
})()
