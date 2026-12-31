// Interaction checks using the production WebView assets and a deterministic native bridge.
const {chromium}=require('playwright'),path=require('node:path'),assert=require('node:assert/strict');
(async()=>{
 const b=await chromium.launch({headless:true,executablePath:process.env.CHROME||'C:/Program Files/Google/Chrome/Application/chrome.exe'});
 const base='https://shiguang.invalid/',temp=path.resolve(process.argv[2]||'scratch');
 const page=await b.newPage({hasTouch:true,isMobile:true,viewport:{width:360,height:720},timezoneId:'Asia/Shanghai'});
 try{
  const errors=[];page.setDefaultTimeout(4800);
  page.on('pageerror',e=>{errors.push(e.message);console.error(e.message)});
  await page.addInitScript(()=>{
   window.calls=[];window.rev='snapshot';window.savedPosition='';
   window.db={folders:['出行','旅行/山林','旅行','长名称 <b>不要渲染</b>','生活','相机','收件箱'],items:[]};
   window.populate=n=>{
    db.items=Array.from({length:n},(_,k)=>({
     id:k+1,name:k===0?'<b>风景</b>.jpg':'原文件 '+(k+1)+'.jpg',type:'图片',
     time:Date.UTC(2025,11-Math.floor(k/20),15)-k,albums:k===0?['出行']:[],tags:[],note:'备注不参与分享',
     takenDay:k===n-1?undefined:k%2?20231212:20220114,size:250000+k,liked:false,trash:false
    }));
   };
   populate(536);
   function done(){
    window.rev+='+';setTimeout(()=>complete('已完成'),8);
   }
   window.Phone={
    options:()=>JSON.stringify({columns:3,outgoingCheck:true,legacyWrite:false,privateView:false,dark:false}),
    snapshot:()=>JSON.stringify(db),snapshotRevision:()=>rev,albumFreeBytes:()=>500000,
    sendBatch:(share,list,revision)=>{calls.push([share,JSON.parse(list),revision]);waiting(false)},
    save:id=>calls.push(['save',id]),immersive:()=>{},layout:()=>{},
    galleryPosition:()=>savedPosition,rememberGallery:(taken,id,off)=>{savedPosition=id?id+','+off:''},
    memberships:(keys,plus,minus,revision)=>{
     const ids=JSON.parse(keys),add=JSON.parse(plus),remove=JSON.parse(minus);
     if(revision!==rev)throw Error('stale membership');
     calls.push(['albums',ids,add,remove]);
     for(const it of db.items)if(ids.includes(it.id))it.albums=[...new Set(it.albums.concat(add))].filter(x=>!remove.includes(x));
     done();
    },
    update:(op,name,keys)=>{
     if(op!=='trash')throw Error(op);
     for(const id of JSON.parse(keys))db.items.find(it=>it.id===id).trash=true;
     done();
    },
    undoTrash:(keys,revision)=>{
     if(revision!==rev)throw Error('stale undo');
     for(const id of JSON.parse(keys))db.items.find(it=>it.id===id).trash=false;
     done();
    },
    inspect:backup=>inspectionStart(backup),endInspection:()=>{},
    privateProblems:start=>JSON.stringify(start?[[32,2]]:[[1,1],[2,0],...Array.from({length:28},(_,k)=>[3+k,0])]),
    privateRecovery:()=>calls.push(['recovery'])
   };
  });
  await page.route(base+'**',r=>r.request().url()===base?r.fulfill({path:path.join(__dirname,'../assets/index.html'),contentType:'text/html; charset=utf-8'}):r.fulfill({path:path.join(temp,'boat.jpg'),contentType:'image/jpeg'}));
  const run=fn=>page.evaluate(fn),btn=k=>page.locator('[data-go="'+k+'"]').last(),click=k=>btn(k).click();
  const ready=()=>page.waitForFunction(()=>!busy),shot=name=>page.screenshot({path:path.join(temp,'r113-'+name+'.png')});
  const text=()=>page.locator('.sheet').last().innerText();
  await page.goto(base);
  await page.waitForSelector('[data-go="open:1"]');
  assert.equal(await page.locator('.group .clockToggle').count(),27);
  await click('timeOptions:5');assert.equal(await page.locator('#galleryCalendar .monthCard').count(),27);
  await page.selectOption('#galleryYear','2024');await page.waitForFunction(()=>[...document.querySelectorAll('#yearGallery2024 img')].slice(0,6).every(img=>img.naturalWidth>0));await shot('months');
  await click('galleryMonth:14');
  assert(await run(()=>Math.abs(galleryPeriods[14].node.getBoundingClientRect().top-main.getBoundingClientRect().top)<3));
  await page.waitForSelector('[data-go="open:281"]');await page.waitForSelector('#galleryHandle:not([hidden])');
  await run(()=>{rememberHome();window.scrollBefore=main.scrollTop;main.scrollTop=0;resumeHome()});
  assert(await run(()=>savedPosition.length>0&&Math.abs(main.scrollTop-scrollBefore)<4));
  const h=await page.locator('#galleryHandle').boundingBox();
  await page.mouse.move(h.x+15,h.y+13);await page.mouse.down();await page.mouse.move(h.x+15,h.y+74,{steps:6});await page.mouse.up();
  assert(await run(()=>main.scrollTop>scrollBefore&&viewId===null));
  await click('galleryTop');assert.equal(await run(()=>main.scrollTop),0);
  await click('timeOptions');await click('timeline:taken');
  assert.deepEqual(await run(()=>Array.from(galleryMonthGroups.keys())),[202312,202201,0]);
  await click('timeOptions');await click('timeline:added');
  console.log('Month covers, year selection, virtual grid position, date drag and unknown dates passed.');
  await click('open:1');await page.waitForFunction(()=>$('.view > img.normal').naturalWidth>0);
  await run(()=>{window.photo=$('.view > img.normal');fitImage(imageZoom(photo),2.5,20,6);window.scale=photo.style.transform});
  const retained=async()=>assert(await run(()=>viewId===1&&photo.isConnected&&photo.style.transform===scale&&!$('#fileShade')));
  await click('outgoing');await shot('share');
  assert(await run(()=>[...document.querySelectorAll('#fileShade .item')].every(row=>row.scrollWidth<=row.clientWidth+1)));
  await click('sendFiles');await click('close');await retained();
  await click('outgoing');await click('sendFiles');await click('confirmOutgoing');
  assert.deepEqual(await run(()=>calls.at(-1).slice(0,2)),[true,[1]]);
  await run(()=>shareReturned());await retained();
  await click('outgoing');await click('putBack');await click('confirmOutgoing');
  await run(()=>batchReturned({saved:1,photos:1,existing:0,remaining:[]}));await click('batchDone');await retained();
  await click('outgoing');await click('putBack');await click('confirmOutgoing');
  await run(()=>operationFailed('putBack','中断',true));await click('close');await retained();
  await click('outgoing');await click('saveLocation');await retained();
  assert.deepEqual(await run(()=>calls.at(-1)),['save',1]);
  await click('assign');assert.equal(await page.locator('#memberList .memberRow').count(),7);
  assert.equal(await page.locator('#memberList b').count(),0);
  const folder=async name=>await page.evaluate(s=>folderIds.get(s),name);
  const travel=await folder('出行'),life=await folder('生活');
  await click('member:'+travel);await page.fill('#memberFilter','生活');await click('member:'+life);
  await click('applyMembers');await ready();await retained();
  assert.deepEqual(await run(()=>calls.at(-1)),['albums',[1],['生活'],['出行']]);
  await click('close');await run(()=>route('albums',folderIds.get('生活')));
  await click('open:1');await click('assign');await click('member:'+life);await click('applyMembers');await ready();
  assert.deepEqual(await run(()=>[viewId,viewerList().length,shown().length]),[1,1,0]);
  await click('close');assert.equal(await run(()=>viewerList().length),0);
  console.log('Single-item outgoing, cancellations, chooser return, zoom retention and folder removal passed.');
  await run(()=>{route('home');db.items[0].albums=['出行'];reload();refresh(true)});
  await click('select');await click('open:1');await click('open:2');await click('assign');
  const mix=btn('member:'+travel);
  assert.equal(await mix.getAttribute('aria-checked'),'mixed');
  for(const state of ['true','false','mixed']){
   await mix.click();assert.equal(await mix.getAttribute('aria-checked'),state);
  }
  assert(await btn('applyMembers').isDisabled());
  await click('member:'+life);await shot('albums');await click('applyMembers');await ready();
  assert.deepEqual(await run(()=>[find(1).albums,find(2).albums]),[['出行','生活'],['生活']]);
  await click('open:1');await click('deleteItem');await click('confirmTrash');await ready();
  assert(await run(()=>find(1).trash&&viewId===2));await shot('undo');
  await click('undoTrash');await ready();
  assert(await run(()=>!find(1).trash&&viewId===2));await click('close');
  await click('select');await click('open:1');await click('open:2');await click('deleteItem');await click('confirmTrash');await ready();
  await click('undoTrash');await ready();
  assert(await run(()=>![find(1),find(2)].some(it=>it.trash)));
  console.log('Mixed memberships, single and batch recycle undo passed.');
  await click('select');await click('all');await click('more');await click('sendFiles');
  assert.equal(await page.locator('.outGroups button').count(),3);await shot('groups');
  await click('outGroup:0');
  for(const dims of [[320,600],[844,390],[390,820]]){
   await page.evaluate(night=>{dark=night;applyTheme()},dims[0]===844);
   await page.setViewportSize({width:dims[0],height:dims[1]});
   await page.locator('.outList summary').click();
   assert(await run(()=>{
    const list=$('.outList ol'),go=$('[data-go="confirmOutgoing"]'),sheet=$('.sheet');
    return go.getBoundingClientRect().bottom<=innerHeight+1&&go.getBoundingClientRect().top>=0&&
     list.scrollHeight>list.clientHeight&&list.clientHeight>0&&sheet.scrollWidth<=sheet.clientWidth+1&&sheet.scrollHeight<=sheet.clientHeight+2;
   }),dims.join('x')+' action bar outside viewport');
   await shot('confirm-'+dims[0]);await page.locator('.outList summary').click();
  }
  assert.equal(await page.locator('.outList b').count(),0);assert.equal(await page.locator('.outList li').count(),200);
  await click('confirmOutgoing');
  assert.deepEqual(await run(()=>calls.at(-1)[1]),Array.from({length:200},(_,i)=>i+1));
  await run(()=>shareReturned());
  assert(await run(()=>choosing&&sel.size===536));assert.doesNotMatch(await text(),/成功/);
  await click('outGroup:1');await click('confirmOutgoing');
  assert.deepEqual(await run(()=>calls.at(-1)[1]),Array.from({length:200},(_,i)=>i+201));
  await run(()=>shareReturned());await click('outGroup:2');
  assert.equal(await page.locator('.outList li').count(),136);await click('close');
  await click('more');await click('sendFiles');assert.match(await btn('outGroup:2').innerText(),/上次预览/);await click('close');
  await click('more');await click('putBack');await click('outGroup:0');
  assert.match(await text(),/可能不足/);await click('confirmOutgoing');
  await run(()=>batchReturned({saved:199,photos:199,existing:0,failed:1,remaining:[3]}));
  assert.deepEqual(await run(()=>[sel.size,[...sel][0]]),[337,3]);
  await click('outGroup:1');await click('confirmOutgoing');
  assert.deepEqual(await run(()=>calls.at(-1)[1]),Array.from({length:200},(_,i)=>i+201));
  await run(()=>batchReturned({saved:0,photos:0,existing:200,remaining:[]}));
  await click('outGroup:2');await click('confirmOutgoing');
  await run(()=>batchReturned({saved:0,photos:0,existing:0,remaining:calls.at(-1)[1],shortSpace:true,required:34000000,available:1000}));
  assert.match(await text(),/相册空间不足/);await shot('full');await click('batchDone');
  assert.deepEqual(await run(()=>[...sel]),[3,...Array.from({length:136},(_,i)=>i+401)]);
  await click('cancel');
  console.log('536-item consent, scrollable lists, bounded retry, chooser return and low-storage remainder passed.');
  await run(()=>{privateView=true;route('home')});
  await click('privateInspect');
  await run(()=>inspectionDone({privateOnly:true,total:34,missing:29,damaged:1,unreadable:1,bytes:12000}));
  assert.equal(await page.locator('.privateIssues .issue').count(),30);
  assert.equal(await page.locator('.privateIssues b').count(),0);
  assert.match(await text(),/内容不符/);await click('problemPage:30');assert.match(await text(),/无法读取/);
  await click('privateRecovery');assert.deepEqual(await run(()=>calls.at(-1)),['recovery']);
  await run(()=>inspectionAway());assert.equal(await page.locator('.privateIssues').count(),0);
  await run(()=>{privateView=false;privateClosed(true)});
  assert.doesNotMatch(await text(),/风景|原文件 32/);
  await click('close');
  await run(()=>restoreFinished({added:4,updated:1,ordinaryAdded:1,ordinaryUpdated:0,unchanged:0}));
  assert.match(await text(),/普通图库可见的有新增 1 项/);
  assert.deepEqual(errors,[]);
  console.log('Scoped private issue pagination, no HTML injection, safe recovery handoff and counts passed.');
 }finally{await b.close()}
})().catch(e=>{console.error(e);process.exitCode=1});
