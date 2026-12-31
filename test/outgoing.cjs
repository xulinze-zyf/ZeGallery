const {chromium}=require('playwright'),path=require('path'),assert=require('assert/strict');
(async()=>{
 const b=await chromium.launch({headless:true,executablePath:process.env.CHROME||'C:/Program Files/Google/Chrome/Application/chrome.exe'});
 const base='https://shiguang.invalid/',temp=path.resolve(process.argv[2]||'scratch');
 const page=await b.newPage({hasTouch:true,isMobile:true,viewport:{width:390,height:820},timezoneId:'Asia/Shanghai'});
 try{
  const errors=[];page.setDefaultTimeout(4500);
  page.on('pageerror',e=>{errors.push(e.message);console.error(e.message)});
  await page.addInitScript(()=>{
   window.calls=[];window.secure=false;window.legacy=false;
   window.db={folders:['出游'],items:['海风.jpg','帆船.mp4','<b>路线</b>.pdf','回收.jpg'].map((name,i)=>({
    id:i+1,name,type:['图片','视频','文件','图片'][i],time:Date.UTC(2026,11,26)-i*6000,albums:['出游'],tags:['旅途'],note:'不在分享内容里的备注',size:520000+i,liked:true,trash:i===3
   }))};
   window.Phone={
    options:()=>JSON.stringify({columns:3,outgoingCheck:secure,legacyWrite:legacy,privateView:false,dark:false}),
    snapshot:()=>JSON.stringify(db),snapshotRevision:()=> 'snapshot1',
    sendBatch:(share,list,revision)=>{calls.push([share,JSON.parse(list),revision])},
    cancelOperation:()=>calls.push(['cancel']),
    update:()=>{throw Error('unexpected gallery change')},
    privacy:()=>{throw Error('unexpected scope change')}
   };
  });
  await page.route(base+'**',r=>r.request().url()===base?r.fulfill({path:path.join(__dirname,'../assets/index.html'),contentType:'text/html; charset=utf-8'}):r.fulfill({path:path.join(temp,'boat.jpg'),contentType:'image/jpeg'}));
  await page.goto(base);
  const btn=k=>page.locator('[data-go="'+k+'"]').last(),click=k=>btn(k).click(),calls=()=>page.evaluate(()=>window.calls);
  const snapshot=await page.evaluate(()=>JSON.stringify(db)),body=()=>page.locator('#outConfirm').textContent();
  await click('select');for(const id of [2,1,3])await click('open:'+id);
  for(const [w,h,night] of [[320,600,false],[360,720,true],[390,820,false],[844,390,true]]){
   await page.setViewportSize({width:w,height:h});await page.evaluate(n=>{dark=n;applyTheme()},night);
   await click('more');
   const ok=await page.locator('.outChoices').evaluate(node=>{
    const cards=[...node.querySelectorAll('button')].map(e=>e.getBoundingClientRect());
    return cards.length===2&&cards[0].right<=cards[1].left&&cards.every(r=>r.width>=105&&r.height>=44&&r.right<=innerWidth+1);
   });
   assert(ok,'menu width '+w);
   if(w===390)await page.screenshot({path:path.join(temp,'batch-menu.png')});
   await click('putBack');
   assert.match(await body(),/1 张照片、1 个视频/);assert.match(await body(),/跳过 1 项/);
   assert.doesNotMatch(await body(),/路线|备注/);assert.match(await body(),/Movies\/拾光/);
   if(w===360)await page.screenshot({path:path.join(temp,'batch-putback.png')});
   await page.locator('.outList summary').click();
   await btn('confirmOutgoing').scrollIntoViewIfNeeded();
   assert(await page.locator('.sheet').evaluate(node=>node.scrollWidth<=node.clientWidth+1));
   await click('close');
  }
  await page.setViewportSize({width:390,height:820});
  await page.evaluate(()=>{dark=false;applyTheme();legacy=true;secure=true});
  await click('more');await click('putBack');assert.match(await body(),/Android 8 和 9/);
  assert.match(await btn('confirmOutgoing').textContent(),/验证并放回 2 项/);
  await click('confirmOutgoing');assert.deepEqual(await calls(),[[false,[2,1],'snapshot1']]);
  await page.evaluate(()=>operationProgress('putBack','读回核对副本',1,2,6000,12000,0,-1,true));
  assert.match(await page.locator('.workBox').textContent(),/放回系统相册/);
  await page.evaluate(()=>goBack());assert.deepEqual((await calls()).at(-1),['cancel']);
  await page.evaluate(()=>batchReturned({saved:1,photos:0,existing:0,stopped:true,remaining:[1]}));
  assert.match(await page.locator('#outResult').textContent(),/未完成 1 项/);
  const report=()=>page.locator('.sheet').textContent();
  assert.match(await report(),/Movies\/拾光/);assert.doesNotMatch(await report(),/Pictures\/拾光/);
  await click('selectRemaining');assert.deepEqual(await page.evaluate(()=>[...sel]),[1]);
  await click('more');await click('putBack');await click('confirmOutgoing');
  await page.evaluate(()=>batchReturned({saved:0,photos:0,existing:0,failed:1,remaining:[1]}));
  assert.match(await report(),/未能放回/);assert.doesNotMatch(await report(),/部分文件未放回/);
  await click('selectRemaining');await click('more');await click('putBack');await click('confirmOutgoing');
  await page.evaluate(()=>batchReturned({saved:0,photos:0,existing:1,remaining:[],limited:true}));
  assert.match(await page.locator('#outResult').textContent(),/已有 1 项/);
  await click('batchDone');assert.equal(await page.evaluate(()=>choosing),false);
  await click('select');await click('open:3');await click('more');assert.equal(await btn('putBack').count(),0);
  await click('close');await click('open:2');await click('open:1');await click('more');await click('sendFiles');
  assert.match(await body(),/1 份其他文件/);assert.match(await body(),/接收应用/);
  assert.doesNotMatch(await body(),/不在分享内容里的备注/);
  assert.equal(await page.locator('.outList b').count(),0);
  await page.locator('.outList summary').click();
  await page.screenshot({path:path.join(temp,'batch-share.png')});
  await page.evaluate(()=>{sel.delete(2)});await click('confirmOutgoing');
  assert.equal((await calls()).length,4,'stale selection should never be sent');
  await click('open:2');await click('more');await click('sendFiles');await click('confirmOutgoing');
  assert.deepEqual((await calls()).at(-1),[true,[3,1,2],'snapshot1']);
  await page.evaluate(()=>batchStopped('已取消验证'));
  assert.deepEqual(await page.evaluate(()=>[...sel]),[3,1,2]);
  await page.evaluate(()=>{privateView=true});await click('more');
  assert.equal(await btn('sendFiles').count(),0);assert.equal(await btn('putBack').count(),0);
  await page.evaluate(()=>{action('sendFiles');action('putBack');action('confirmOutgoing');closeLayer();privateView=false;route('home');trash=true;refresh(true)});
  await click('select');await click('open:4');assert.equal(await btn('more').count(),0);
  await page.evaluate(()=>{action('sendFiles');action('putBack');action('confirmOutgoing');route('home');choosing=true;sel=new Set(Array.from({length:201},(_,i)=>i+1));offerOutgoing(true)});
  assert.match(await page.locator('.sheet').textContent(),/每次最多 200 项/);
  assert.equal(await btn('confirmOutgoing').count(),0);assert.equal((await calls()).length,5);
  assert.equal(snapshot,await page.evaluate(()=>JSON.stringify(db)));assert.deepEqual(errors,[]);
  console.log('Outbound UI: four sizes, light/dark, mixed selection, privacy, consent, progress, cancellation and retry passed.');
 }finally{await b.close()}
})().catch(e=>{console.error(e);process.exitCode=1});
