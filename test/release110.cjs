// Exercise Android bridge shapes against the actual app HTML.
const {chromium}=require('playwright'),path=require('node:path'),assert=require('node:assert/strict');
(async()=>{
 const browser=await chromium.launch({headless:true,executablePath:process.env.CHROME||'C:/Program Files/Google/Chrome/Application/chrome.exe'});
 const root=path.resolve(process.argv[2]||'scratch'),errors=[];
 try{
  const page=await browser.newPage({isMobile:true,hasTouch:true,viewport:{width:360,height:680},timezoneId:'Asia/Shanghai'});
  page.on('pageerror',e=>errors.push(e.message));page.setDefaultTimeout(4000);
  await page.addInitScript(()=>{
   const when=Date.UTC(2025,11,31,17);
   window.db={items:[],folders:[]};window.reads=0;window.rev='a';window.seen=0;
   window.populate=()=>{
    db={folders:['出行','出行/春游','手动'],orders:[['手动',[3,2]]],
     items:Array.from({length:34},(_,k)=>({id:k+1,type:k===33?'文件':'图片',
      name:k===33?'行程.pdf':k===0?'<img src=x>海边.jpg':'海边 '+k+'.jpg',
      time:when-k,liked:false,size:3200,trash:false,tags:['海'],note:'云',
      takenDay:k<1?20240229:k<19?20251012:k<30?20211231:undefined,
      albums:k===2||k===1?['手动']:[]}))};
   };
   const deliver=it=>{
    const base=window.bad?'old':rev;window.bad=false;rev+='x';
    const edit=JSON.parse(JSON.stringify({base,revision:rev,item:it}));
    setTimeout(()=>complete('已保存',false,edit),5);
   };
   window.Phone={
    snapshot:()=>{reads++;return JSON.stringify(db)},snapshotRevision:()=>rev,
    options:()=>JSON.stringify({columns:3,byCapture:!!window.chosen,storageUnderstood:!!seen}),
    immersive:()=>{},stop:()=>{},start:(f,share)=>{window.shared=share;syncLan()},
    status:()=>JSON.stringify({paired:true,added:1,count:2,url:'http://example.invalid',share:window.shared}),
    sortByCapture:value=>window.chosen=value,storageUnderstood:()=>seen++,
    cancelOperation:()=>operationCancelling(),endInspection:()=>{},readDates:()=>datesRead(0),moveSize:()=>0,
    update:(op,name,raw)=>{
     const it=db.items[JSON.parse(raw)[0]-1];
     if(op==='add'){if(!db.folders.includes(name))db.folders.push(name);it.albums.push(name)}
     else if(op==='love'||op==='unlove')it.liked=op==='love';else throw Error(op);
     deliver(it);
    },
    annotate:(raw,mode,tags,note)=>{const it=db.items[JSON.parse(raw)[0]-1];it.tags=tags.split(' ');it.note=note;deliver(it)}
   };
  });
  await page.route('https://shiguang.invalid/**',r=>r.request().url().endsWith('.invalid/')?
   r.fulfill({path:path.resolve(__dirname,'../assets/index.html'),contentType:'text/html; charset=utf-8'}):
   r.fulfill({path:path.resolve(__dirname,'boat.jpg'),contentType:'image/jpeg'}));
  const load=()=>page.goto('https://shiguang.invalid/');
  const b=k=>page.locator('[data-go="'+k+'"]').last(),click=k=>b(k).click();
  const screen=name=>page.screenshot({path:path.join(root,'110-'+name+'.png')});
  const done=()=>page.waitForFunction(()=>!busy);
  const read=()=>page.evaluate(()=>reads);
  await load();
  await screen('empty');
  assert.equal(await b('filter:文件').count(),0);
  await click('returning');await click('inbound');assert(await b('scan').isVisible());await click('close');
  await click('returning');await click('restore');assert(await b('restoreYes').isVisible());await click('close');
  await click('computer');await click('connect');assert.equal(await page.evaluate(()=>window.shared),false);
  await page.locator('details.explain summary').click();assert.match(await page.locator('details.explain').innerText(),/端口号/);
  await page.evaluate(()=>populate());await click('close');
  assert.match(await page.locator('.libraryHint').innerText(),/电脑发来/);await click('noticeOK');await page.evaluate(()=>importComplete('已导入',1));
  assert.equal(await page.locator('.libraryHint').count(),0);assert.equal(await page.evaluate(()=>seen),1);
  await load();await page.evaluate(()=>{populate();importComplete('已导入',1)});
  assert.match(await page.locator('.libraryHint').innerText(),/原文件仍保留/);
  await screen('first');await click('noticeOK');await click('filter:文件');
  assert.deepEqual(await page.evaluate(()=>shown().map(it=>it.id)),[34]);await click('filter:全部');
  await click('import');assert.equal(await page.locator('.sheet [data-go="storage"],.sheet [data-go="drop"],.sheet [data-go="migration"]').count(),0);
  await click('close');await click('settings');await click('migration');
  assert.equal(await page.locator('#legacyMove').isChecked(),false);await click('close');
  await click('timeOptions');await click('timeline:taken');
  assert.equal(await page.evaluate(()=>window.chosen),true);
  assert.deepEqual(await page.evaluate(()=>[...main.querySelectorAll('h2')].map(n=>n.dataset.label)),['2025年10月','2024年2月','2021年12月','日期未知']);
  await screen('timeline');await click('timeOptions');await screen('time');
  await page.selectOption('#jumpPeriod','2');assert(await page.evaluate(()=>main.scrollTop>360));
  await page.evaluate(()=>route('albums',folderIds.get('手动')));
  assert.deepEqual(await page.evaluate(()=>shown().map(it=>it.id)),[3,2]);assert.equal(await b('timeOptions').count(),0);
  await click('manageAlbum');assert(await b('drop').isVisible()&&await b('photoOrder').isVisible());await click('close');
  await page.evaluate(()=>{route('home');action('timeline:added');view(1)});
  await page.waitForFunction(()=>$('.view > img.normal').naturalWidth>0);
  const initial=await read();await page.evaluate(()=>{window.photo=$('.view > img.normal');fitImage(imageZoom(photo),2.5,41,7);window.scale=photo.style.transform});
  await click('like');await done();await click('details');await page.fill('#tagField','海 旅行');await page.fill('#noteField','退潮');await page.click('#saveLabels');await done();
  await click('assign');const dest=await page.evaluate(()=>folderIds.get('出行/春游'));await click('put:'+dest);await done();
  assert.deepEqual(await page.evaluate(()=>[viewId,find(1).liked,find(1).note,find(1).searchable.includes('退潮'),photo.isConnected&&photo.style.transform===scale,albums[folderIds.get('出行')].cover,albums[folderIds.get('出行/春游')].direct.has(1),tagList.find(t=>t.name==='旅行').n]),[1,true,'退潮',true,true,1,true,1]);
  assert.equal(await read(),initial);
  await page.evaluate(()=>window.bad=true);await click('like');await done();
  assert.equal(await read(),initial+1);
  await click('assign');await click('put:'+await page.evaluate(()=>folderIds.get('手动')));await done();
  assert.equal(await read(),initial+2);
  assert(await page.evaluate(()=>photo.isConnected&&photo.style.transform===scale));
  await page.evaluate(()=>{db.folders.push('新收藏夹');stay=1;waiting(true);Phone.update('add','新收藏夹','[1]')});await done();
  assert.equal(await read(),initial+3);assert(await page.evaluate(()=>folderIds.has('新收藏夹')));
  const before=await read();
  for(let n=2;n<=31;n++){
   await page.evaluate(n=>{view(n);window.original=$('.view > img.normal');action('assign');action('put:'+folderIds.get('出行/春游'))},n);
   await done();
   assert(await page.evaluate(id=>viewId===id&&original.isConnected&&find(id).albums.includes('出行/春游'),n));
  }
  assert.equal(await read(),before);
  await page.evaluate(()=>closeLayer());assert.equal(await page.evaluate(()=>albums[folderIds.get('出行')].all.size),31);
  await page.evaluate(()=>operationProgress('restore','正在读取并校验备份',4,8,200*1048576,800*1048576,350*1048576,1920*1048576,true));
  assert(await page.evaluate(()=>document.activeElement.classList.contains('workBox')&&main.inert&&layer.inert));
  assert(await page.evaluate(()=>!notice.textContent&&$('#cancelJob').getBoundingClientRect().height>=44));
  assert.equal(await page.locator('#workPct').textContent(),'25%');assert.match(await page.locator('#workSpace').textContent(),/预计额外需要/);await screen('progress');
  await page.click('#cancelJob');assert(await page.locator('#cancelJob').isDisabled());
  await page.evaluate(()=>operationFailed('restore','已取消操作。',true));assert.equal(await b('verifyBackup').count(),0);await click('close');
  await page.evaluate(()=>operationFailed('restore','手机存储空间不足。',false,35*1048576,21*1048576));
  assert.match(await page.locator('.sheet').innerText(),/35.*21.*16 MB/);
  assert(await b('verifyBackup').isVisible());await click('close');
  await page.evaluate(()=>operationProgress('restore','正在保存合并结果',8,8,800*1048576,800*1048576,350*1048576,1920*1048576,false));
  assert(await page.locator('#cancelJob').isHidden());
  await page.evaluate(()=>restoreFinished({added:0,updated:1,recovered:1,notes:1,liked:1,labels:1,unchanged:0,examples:[1,9999]}));
  const text=await page.locator('.sheet').innerText();assert.match(text,/新增 0 项，更新 1 项/);assert.match(text,/从回收站恢复/);
  assert(!text.includes('海边.jpg'));await screen('result');
  await page.click('details.explain summary');assert.equal(await page.locator('.issue').count(),1);
  assert.equal(await page.locator('.issue img').count(),0);assert.match(await page.locator('.issue').textContent(),/<img src=x>/);
  await click('close');await page.evaluate(()=>restoreFinished({added:0,updated:0,unchanged:1,examples:[]}));
  assert.match(await page.locator('.sheet').innerText(),/内容相同，图库没有变化/);
  await click('close');await page.evaluate(()=>restoreFinished({added:0,updated:0,unchanged:1,folders:1,examples:[]}));
  assert.match(await page.locator('.sheet').innerText(),/新增 1 个收藏夹/);
  await click('close');assert(await page.evaluate(()=>!main.inert&&!layer.inert));
  assert.deepEqual(errors,[]);
  console.log('1.10 gallery, date groups, notices, menu, transfer, 30 viewer edits, reload guards and ZIP result UI passed');
 }finally{await browser.close()}
})().catch(e=>{console.error(e);process.exitCode=1});
