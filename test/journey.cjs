const {chromium}=require('playwright'),path=require('path'),assert=require('assert/strict');
(async()=>{
 const b=await chromium.launch({headless:true,executablePath:process.env.CHROME||'C:/Program Files/Google/Chrome/Application/chrome.exe'});
 const page=await b.newPage({hasTouch:true,isMobile:true,viewport:{width:390,height:820},timezoneId:'Asia/Shanghai'});
 const temp=path.resolve(process.argv[2]||'scratch'),errors=[];
 try{
  const base='https://shiguang.invalid/';
  page.setDefaultTimeout(4000);
  page.on('pageerror',e=>{errors.push(e.message);console.error(e.message)});
  page.on('dialog',d=>d.accept());
  await page.addInitScript(()=>{
   const time=Date.UTC(2026,11,13,1);
   const albums=['海边','登山','猫咪','学习','生活','人物','插画','登山/冬天'];
   window.db={folders:albums,pinned:['海边'],orders:[],items:Array.from({length:130},(_,j)=>({
    id:j+1,name:'图'+j+'.jpg',type:'图片',time:time-j*86400000,albums:j<5?[]:['海边'],tags:[],size:20100,trash:false,liked:false}))};
   window.media=Array.from({length:1800},(_,j)=>['p'+j,'设备'+j+'.jpg','cam','相机',(time-j*36000000)/1000,0,time-j*36000000,19000+j]);
   if(localStorage.newer){
    media.unshift(...Array.from({length:17},(_,j)=>['pnew'+j,'较新.jpg','cam','相机',time/1000,0,time,8000+j]));
    media=media.filter(a=>a[0]!=='p1');
    media.find(a=>a[0]==='p2')[7]+=22;
   }
   window.Phone={
    choose:(dest,media)=>window.chose=[dest,media,''],
    chooseTagged:(dest,tags)=>window.chose=[dest,true,tags],
    snapshot:()=>JSON.stringify(db),mediaAccess:()=>2,pickerColumns:()=>5,pickerLayout:()=>{},
    mediaStart:()=>{pickerLoading(5);pickerReady(5,media.length,2,false)},
    mediaLeave:()=>{},mediaPage:(_,i)=>JSON.stringify(media.slice(i,i+400)),
    readPickMemory:flag=>localStorage[flag?'draft':'position']||'',
    rememberPick:(flag,s)=>{localStorage[flag?'draft':'position']=s;return true},
    mediaImport:(seq,keys,dest,tags)=>{window.result={keys:JSON.parse(keys),dest,tags};pickerAccepted();localStorage.draft='';complete('保存成功')},
    update:(op,name,keys)=>{
     const ids=JSON.parse(keys);window.operation={op,name,ids};
     if(op==='order'){
      if(window.failOrder){window.failOrder=false;return setTimeout(()=>complete('模拟写入失败',true),10)}
      db.orders=ids.length?[[name,ids]]:[];
      return setTimeout(()=>complete('保存成功'),5);
     }
     if(window.failed){window.failed=false;return setTimeout(()=>complete('空间不够',true),5)}
     const it=db.items.find(i=>i.id===ids[0]);
     if(op==='fileOne'){it.albums.push(name);if(!db.folders.includes(name))db.folders.push(name)}
     else if(op==='undoFile')it.albums=it.albums.filter(n=>n!==name);
     else throw Error('Unexpected '+op);
     setTimeout(()=>filed(),10);
    }
   };
  });
  await page.route(base+'**',r=>r.request().url()===base?r.fulfill({path:path.join(__dirname,'../assets/index.html'),contentType:'text/html; charset=utf-8'}):r.fulfill({path:path.join(temp,'boat.jpg'),contentType:'image/jpeg'}));
  await page.goto(base);
  const btn=a=>page.locator('[data-go="'+a+'"]').last(),click=a=>btn(a).click();
  const selected=()=>page.evaluate(()=>[...picker.selected.keys()]);
  const open=async()=>{await click('import');await click('choosemedia');await page.waitForSelector('.pickTile')};
  const cdp=await page.context().newCDPSession(page);
  const touch=(type,x,y)=>cdp.send('Input.dispatchTouchEvent',{type,touchPoints:type==='touchEnd'?[]:[{id:1,x,y}]});
  const slide=async(x,y,dx,dy,hold=0)=>{
   await touch('touchStart',x,y);if(hold)await page.waitForTimeout(hold);
   for(let i=1;i<=9;i++)await touch('touchMove',x+dx*i/9,y+dy*i/9);
   await touch('touchEnd');await page.waitForTimeout(200);
  };
  await open();
  const tile=await btn('pick:p0').boundingBox(),x=tile.x+30,y=tile.y+30;
  await slide(x,y,238,0);assert.deepEqual(await selected(),[]);
  await slide(x,y,238,0,540);assert.deepEqual(await selected(),['p0','p1','p2','p3']);
  await slide(x+235,y,-234,0,540);assert.deepEqual(await selected(),[]);
  await slide(x,y,238,0,540);
  console.log('Horizontal slide requires preview. Sweep and reverse deselection passed');
  await click('classify');await page.selectOption('#pickTarget','猫咪');await page.fill('#pickTags','假期 海边');await page.locator('#pickClassForm button[type=submit]').click();
  const grip=await page.locator('#dateHandle').boundingBox();
  const last=await btn('pick:p4').boundingBox();assert(grip.x>=last.x+last.width-1,'time rail overlaps thumbnails');
  await slide(grip.x+12,grip.y+18,0,242);
  // Position writes are debounced after the browser delivers its last scroll event.
  await page.waitForFunction(()=>{
   const saved=JSON.parse(localStorage.position||'null'),top=document.querySelector('#pickScroll').scrollTop;
   return top>6000&&saved&&saved.top===top&&Array.isArray(saved.point);
  });
  const pos=await page.evaluate(()=>({top:document.querySelector('#pickScroll').scrollTop,point:JSON.parse(localStorage.position).point}));
  assert(pos.top>6000);assert.equal((await selected()).length,4);
  await click('close');await page.evaluate(()=>{localStorage.newer=1});
  await page.reload();await open();
  await page.waitForSelector('[data-go="resumeDraft"]');
  assert.deepEqual(await selected(),['p0','p3']);
  assert(await page.evaluate(({point})=>{
   const n=picker.matches.findIndex(it=>it.id===point[0]);
   return Math.abs(document.querySelector('#pickScroll').scrollTop-(Math.floor(n/picker.cols)+point[3])*picker.pitch)<2;
  },pos));
  await click('resumeDraft');await click('latest');
  assert.equal(await page.locator('#pickScroll').evaluate(e=>e.scrollTop),0);
  await click('pickSubmit');
  assert.deepEqual(await page.evaluate(()=>result),{keys:['p0','p3'],dest:'猫咪',tags:'假期 海边'});
  await open();assert.deepEqual(await selected(),[]);
  await click('months');await click('month:202509');await click('pick:'+await page.evaluate(()=>picker.matches[2].id));
  await click('pausePick');await page.reload();await open();
  await click('resumeDraft');assert.equal(await page.evaluate(()=>picker.month),202509);
  await click('pickReview');await click('clearDraft');assert.deepEqual(await selected(),[]);
  await click('latest');
  await click('pick:p0');await page.waitForTimeout(350);await page.reload();await open();
  await click('dropDraft');assert.deepEqual(await selected(),[]);await click('close');
  console.log('Timeline handle, anchor after insertions, draft reopen, deleted + changed files, tags and month resume passed');
  const issues=[];
  await open();await click('pick:pnew0');await click('pick:pnew1');
  await page.evaluate(()=>{
   pickerPaused();window.first=media.shift();pickerLoading(9);pickerReady(9,media.length,2,true);
  });
  await page.waitForSelector('[data-go="retryPicker"]');await page.waitForTimeout(300);
  if(await page.evaluate(()=>JSON.parse(localStorage.draft).picks.length!==2))issues.push('partial scan overwrote draft');
  await page.evaluate(()=>media.unshift(first));await click('retryPicker');await page.waitForSelector('.pickTile');
  if((await selected()).length!==2)issues.push('retry lost temporarily unavailable item');
  // Android can report a complete scan of a restricted selection after a permission change.
  // Closing that screen must not discard a draft that can be restored with broader access.
  const limited=async()=>{
   await page.evaluate(()=>{pickerPaused();window.first=media.shift();pickerLoading(11);pickerReady(11,media.length,1,false)});
   await page.waitForFunction(()=>!!picker.pendingScan||picker.canSave);
  };
  const saved=()=>page.evaluate(()=>JSON.parse(localStorage.draft).picks.map(row=>row[0]));
  await limited();await page.evaluate(()=>goBack());
  assert.deepEqual(await saved(),['pnew0','pnew1'],'limited grant silently overwrote the selection on back');
  await page.evaluate(()=>media.unshift(first));await open();await click('resumeDraft');
  await limited();assert.equal(await page.locator('.pickTile').count(),0);
  assert.equal(await page.locator('[data-go="allowPicker"]').count(),1);
  await page.evaluate(()=>media.unshift(first));await click('allowPicker');await page.waitForSelector('.pickTile');
  assert.deepEqual(await selected(),['pnew0','pnew1']);
  console.log('Reduced media access kept the previous draft, restoring permission recovered the original order');
  const partial=async()=>{
   await page.evaluate(()=>{pickerPaused();window.first=media.shift();pickerLoading(10);pickerReady(10,media.length,2,true)});
   await page.waitForSelector('[data-go="usePartial"]');
  };
  await partial();await page.evaluate(()=>goBack());
  assert.deepEqual(await page.evaluate(()=>JSON.parse(localStorage.draft).picks.map(row=>row[0])),['pnew0','pnew1']);
  await page.evaluate(()=>media.unshift(first));await open();await click('resumeDraft');
  await partial();await click('usePartial');assert.deepEqual(await selected(),['pnew1']);
  await page.evaluate(()=>media.unshift(first));
  console.log('Partial scan: retry, back without losing the draft, explicit opt-out and order passed');
  await click('pickReview');await click('clearDraft');await click('close');
  const reopenDraft=async()=>{await click('import');await click('choosemedia');await page.waitForSelector('[data-go="resumeDraft"]')};
  await open();
  const anchor=()=>page.evaluate(()=>picker.matches[Math.floor(document.querySelector('#pickScroll').scrollTop/picker.pitch)*picker.cols]?.id);
  await page.locator('#pickScroll').evaluate(e=>e.scrollTop=6400);
  const before=await anchor();
  await page.setViewportSize({width:740,height:390});await page.waitForTimeout(150);
  if(await anchor()!==before)issues.push('rotation lost visible photo');
  await page.setViewportSize({width:390,height:820});await page.waitForTimeout(150);
  const beforeRefresh=await anchor();
  await page.evaluate(()=>{
   pickerPaused();
   media.unshift(...media.slice(0,20).map(([id,...rest])=>['pfresh'+id,...rest]));
   Phone.mediaStart();
  });
  await page.waitForSelector('.pickTile');
  if(await anchor()!==beforeRefresh)issues.push('refresh after camera insert lost visible photo');
  await click('close');
  await page.evaluate(()=>{
   localStorage.position=JSON.stringify({v:1,top:0,month:200101});
   const [id,name,bucket,album,date,seconds,taken,bytes]=media[30];
   localStorage.draft=JSON.stringify({v:1,dest:'旧相册',tags:'假期',picks:[[id,date,name,bytes,taken,seconds,bucket]]});
  });
  await reopenDraft();
  if(await page.evaluate(()=>picker.month!==null))issues.push('stale month opened empty grid');
  if(await page.evaluate(()=>picker.dest!==''||picker.tags!=='假期'||picker.selected.size!==1))issues.push('draft retained deleted folder');
  await click('resumeDraft');await click('close');await reopenDraft();
  assert(await page.evaluate(()=>picker.missingDest&&picker.tags==='假期'&&picker.selected.size===1),'missing folder warning disappeared after closing the draft');
  await page.evaluate(()=>window.result=null);
  await click('resumeDraft');await click('pickSubmit');
  assert(await page.locator('#pickClassForm').count(),'import ran without confirming a missing destination');
  assert(!await page.evaluate(()=>window.result),'unconfirmed import');
  await page.selectOption('#pickTarget',':new');
  await page.fill('#newPickFolder',' 猫咪 ');await page.locator('#pickClassForm button[type=submit]').click();
  assert(await page.locator('#pickClassForm').isVisible(),'new path silently merged into an existing folder');
  await page.fill('#newPickFolder','旅行/新计划');await page.locator('#pickClassForm button[type=submit]').click();
  await click('close');await page.reload();await reopenDraft();
  assert.equal(await page.evaluate(()=>picker.dest),'旅行/新计划');
  await click('resumeDraft');await click('systemMedia');
  assert.deepEqual(await page.evaluate(()=>chose),['旅行/新计划',true,'假期']);
  await reopenDraft();assert.equal((await selected()).length,1);
  await click('dropDraft');await click('close');
  await page.evaluate(()=>{
   const [id,name,bucket,album,date,seconds,taken,bytes]=media[30];
   localStorage.draft=JSON.stringify({v:1,dest:'猫咪',missingDest:true,newTarget:false,tags:'保留',picks:[[id,date,name,bytes,taken,seconds,bucket]]});
  });
  await reopenDraft();assert(await page.evaluate(()=>picker.missingDest&&picker.dest===''&&picker.tags==='保留'));
  await click('dropDraft');await click('close');
  await open();await click('pick:pnew0');await click('classify');await page.selectOption('#pickTarget',':new');
  await page.fill('#newPickFolder','海边/计划中');await page.fill('#pickTags','未提交 标签');
  await page.evaluate(()=>{pickerPaused();Phone.mediaStart()});await page.waitForSelector('.pickTile');
  if(!await page.evaluate(()=>document.querySelector('#pickTarget')?.value===':new'&&document.querySelector('#newPickFolder')?.value==='海边/计划中'&&document.querySelector('#pickTags')?.value==='未提交 标签'))issues.push('lost pending folder and tags on app switch');
  if(await page.locator('#pickClassForm').count())await click('pickerPanelClose');
  assert.deepEqual(await page.evaluate(()=>[picker.dest,picker.tags,...picker.selected.keys()]),['','','pnew0']);
  await click('classify');await page.selectOption('#pickTarget','猫咪');await page.fill('#pickTags','已核对');
  await page.evaluate(()=>Phone.mediaStart());await page.waitForSelector('.pickTile');
  if(!await page.evaluate(()=>document.querySelector('#pickTarget')?.value==='猫咪'&&document.querySelector('#pickTags')?.value==='已核对'))issues.push('lost pending existing target on refresh');
  else{
   await page.locator('#pickClassForm button[type=submit]').click();
   assert.deepEqual(await page.evaluate(()=>[picker.dest,picker.tags]),['猫咪','已核对']);
  }
  await click('pickReview');await click('clearDraft');await click('close');
  await click('filter:未分类');await click('quick');
  assert.equal(await page.evaluate(()=>viewId),1);
  await click('fileInto:7');await page.waitForFunction(()=>viewId===2);
  assert.deepEqual(await page.evaluate(()=>db.items[0].albums),['海边']);
  await click('undoQuick');await page.waitForFunction(()=>viewId===1);
  assert.deepEqual(await page.evaluate(()=>db.items[0].albums),[]);
  await click('skipQuick');await click('undoQuick');assert.equal(await page.evaluate(()=>viewId),1);
  await page.evaluate(()=>window.failed=true);await click('fileInto:7');await page.waitForFunction(()=>!busy);
  assert.equal(await page.evaluate(()=>viewId),1);
  await click('moreQuick');await page.fill('#quickNew input','度假');
  await page.evaluate(()=>window.failed=true);await page.locator('#quickNew button').click();await page.waitForFunction(()=>!busy);
  assert(await page.evaluate(()=>document.querySelector('#quickNew input')?.value==='度假'&&viewId===1),'failed quick filing discarded folder name');
  await page.locator('#quickNew button').click();
  await page.waitForFunction(()=>viewId===2);assert.deepEqual(await page.evaluate(()=>db.items[0].albums),['度假']);
  await click('undoQuick');await page.waitForFunction(()=>viewId===1);
  if(await page.evaluate(()=>!!albums[folderIds.get('度假')].cover))issues.push('undo left stale folder cover');
  await click('fileInto:'+await page.evaluate(()=>folderIds.get('度假')));await page.waitForFunction(()=>viewId===2);
  console.log('Rotation, live refresh, unavailable month, draft destination and cover undo passed');
  for(let i=0;i<4;i++)await click('skipQuick');
  await page.waitForSelector('.quickDone');await click('endQuick');
  assert.equal(await page.evaluate(()=>shown().length),4);
  await click('select');await click('open:2');await click('more');await click('quickSelected');await click('fileInto:8');
  await page.waitForSelector('.quickDone');await click('endQuick');
  console.log('Quick filing, skipped item, undo, write failure, new folder, selected items and counter passed');
  await click('albums');await page.locator('.albums .album').first().click();await click('photoOrder');
  const ids=await page.evaluate(()=>layoutDraft.ids);
  const rowAtTop=()=>page.evaluate(()=>Math.floor(document.querySelector('#orderScroll').scrollTop/layoutDraft.pitch));
  const priorSize=page.viewportSize();
  await page.evaluate(()=>document.querySelector('#orderScroll').scrollTop=layoutDraft.pitch*14.3);
  const priorRow=await rowAtTop();
  await page.setViewportSize({width:810,height:390});await page.waitForTimeout(170);
  if(await rowAtTop()!==priorRow)issues.push('rotating lost current row during album reordering');
  await page.setViewportSize(priorSize);await page.waitForTimeout(150);
  await page.evaluate(()=>document.querySelector('#orderScroll').scrollTop=0);await page.waitForTimeout(180);
  const h=await page.locator('.movePhoto').first().boundingBox();
  await slide(h.x+18,h.y+18,127,127);
  assert.equal(await page.evaluate(()=>layoutDraft.ids[4]),ids[0]);
  await click('toPhoto:1');await click('toPhoto:5');
  assert.equal(await page.evaluate(()=>layoutDraft.ids[5]),ids[2]);
  const expected=await page.evaluate(()=>layoutDraft.ids);
  await page.evaluate(()=>window.failOrder=true);
  await click('savePhotos');await page.waitForFunction(()=>!busy);
  if(!await page.evaluate(ids=>layoutDraft&&String(ids)===String(layoutDraft.ids),expected))issues.push('photo order lost after failed write');
  assert.deepEqual(issues,[]);
  await click('savePhotos');await page.waitForFunction(()=>!busy&&!layoutDraft);
  assert.deepEqual(await page.evaluate(()=>shown().map(i=>i.id)),expected);
  await click('open:'+expected[0]);await click('next');assert.equal(await page.evaluate(()=>viewId),expected[1]);await click('close');
  await click('photoOrder');await click('toPhoto:1');await click('toPhoto:4');await click('close');
  assert.deepEqual(await page.evaluate(()=>shown().map(i=>i.id)),expected);
  await click('photoOrder');await click('resetPhotos');await page.waitForFunction(()=>!busy&&!layoutDraft);
  assert.deepEqual(await page.evaluate(()=>shown().map(i=>i.id)),ids);
  await page.setViewportSize({width:320,height:590});await click('photoOrder');
  assert(await page.locator('.photoOrder').evaluate(e=>e.scrollWidth===e.clientWidth));
  await click('close');await click('home');await open();
  assert(await page.locator('.picker').evaluate(e=>e.scrollWidth===e.clientWidth));
  assert.deepEqual(errors,[]);
  console.log('Touch drag, tap move, ordered browsing, cancel, reset and narrow layout passed');
 }catch(e){
  console.error(await page.evaluate(()=>document.body.innerText.slice(-240)));
  await page.screenshot({path:path.join(temp,'journey-failure.png')});throw e
 }finally{await b.close()}
})().catch(e=>{console.error(e);process.exitCode=1});
