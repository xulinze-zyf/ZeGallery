const {chromium}=require('playwright'),path=require('path'),assert=require('assert/strict');
(async()=>{
 const b=await chromium.launch({headless:true,executablePath:process.env.CHROME||'C:/Program Files/Google/Chrome/Application/chrome.exe'});
 const base='https://shiguang.invalid/',temp=path.resolve(process.argv[2]||'scratch');
 const page=await b.newPage({hasTouch:true,isMobile:true,viewport:{width:390,height:820},timezoneId:'Asia/Shanghai'});
 try{
  const errors=[];page.setDefaultTimeout(5000);
  page.on('pageerror',e=>{errors.push(e.message);console.error(e.message)});
  await page.addInitScript(()=>{
   const now=Date.UTC(2026,11,13,4);
   window.db={folders:['出游','出游/海边'],items:['日落.jpg','短片.mp4','手记.pdf','废图.jpg'].map((name,i)=>({
    id:i+1,name,type:['图片','视频','文件','图片'][i],time:now-i*86400000,albums:['出游/海边'],tags:['海风'],note:'相片备注',size:54000,liked:true,trash:i===3
   }))};
   window.events=[];window.grant=false;
   window.media=Array.from({length:230},(_,i)=>['p'+i,'实拍'+i+'.jpg','cam','相机',(now-i*9000)/1000,0,now-i*9000,54000+i]);
   window.Phone={
    options:()=>JSON.stringify({columns:3,albumActions:true,privateView:false,dark:false}),
    snapshot:()=>JSON.stringify(db),originalAccess:()=>grant,mediaAccess:()=>2,pickerColumns:()=>5,
    mediaStart:()=>{pickerLoading(9);pickerReady(9,media.length,2,false)},
    mediaPage:(_,i)=>JSON.stringify(media.slice(i,i+400)),mediaLeave:()=>{},
    readPickMemory:()=>'',rememberPick:()=>true,
    mediaMove:(generation,json,folder,tags)=>{
     if(window.rejected){albumAccessDenied(true);return}
     events.push(['move',generation,JSON.parse(json),folder,tags]);
     pickerAccepted();importComplete('新增 2 项',2,true)
    },
    mediaImport:(generation,json,folder,tags)=>{
     events.push(['copy',generation,JSON.parse(json),folder,tags]);
     pickerAccepted();importComplete('新增 1 项',1)
    },
    albumOriginals:json=>events.push(['check',JSON.parse(json)]),
    privacy:()=>{throw Error('An external album operation changed app visibility')},
    update:()=>{throw Error('An external album operation changed the catalog')}
   }
  });
  await page.route(base+'**',r=>r.request().url()===base?r.fulfill({path:path.join(__dirname,'../assets/index.html'),contentType:'text/html; charset=utf-8'}):r.fulfill({path:path.join(temp,'boat.jpg'),contentType:'image/jpeg'}));
  await page.goto(base);
  const btn=k=>page.locator('[data-go="'+k+'"]').last(),click=k=>btn(k).click(),events=()=>page.evaluate(()=>window.events);
  const open=async()=>{await click('import');await click('choosemedia');await page.waitForSelector('.pickTile')};
  const first=await page.evaluate(()=>JSON.stringify(db));
  await click('open:1');
  await click('albumOriginals');assert.match(await page.locator('#fileShade').textContent(),/拍摄地点/);
  await click('close');assert.equal(await page.evaluate(()=>viewId),1);assert.deepEqual(await events(),[]);
  await click('albumOriginals');await click('albumCheck');assert.deepEqual(await events(),[['check',[1]]]);
  assert(await page.locator('.viewer').isVisible());
  await page.evaluate(()=>albumAccessDenied(false));assert.match(await page.locator('#fileShade').textContent(),/原图已保留/);
  await click('close');assert.equal(await page.evaluate(()=>viewId),1);
  await page.evaluate(()=>albumPhotoUpdated());
  assert.equal(await page.evaluate(()=>viewId),1);
  assert(await page.locator('.viewer').isVisible());
  await click('deleteItem');
  assert.match(await page.locator('#removeNote').textContent(),/可能只剩这一份/);
  await click('cancelRemoval');
  await page.evaluate(()=>{grant=true});
  await click('albumOriginals');assert.doesNotMatch(await page.locator('#fileShade').textContent(),/拍摄地点/);
  await click('close');await click('close');
  await click('open:3');assert.equal(await btn('albumOriginals').count(),0);await click('close');
  await click('select');for(const id of [1,2,3])await click('open:'+id);
  await click('more');await click('albumOriginals');assert.match(await page.locator('.sheet').textContent(),/2 项/);
  assert.match(await page.locator('.sheet').textContent(),/已跳过 1 项/);
  await click('albumCheck');assert.deepEqual((await events()).at(-1),['check',[1,2]]);
  await click('cancel');assert.equal(await page.evaluate(()=>JSON.stringify(db)),first);
  await open();assert(await btn('pickMove').isDisabled());await click('pick:p0');await click('pick:p1');
  await click('classify');await page.selectOption('#pickTarget','出游/海边');await page.fill('#pickTags','海风 假期');await page.locator('#pickClassForm button[type=submit]').click();
  for(const [width,height] of [[320,600],[360,720],[390,820],[844,390]]){
   await page.setViewportSize({width,height});await page.waitForTimeout(180);
   await page.waitForSelector('.pickBottom');
   const layout=await page.locator('.pickBottom').evaluate(el=>{
    const targets=[...el.querySelectorAll('button')].map(b=>b.getBoundingClientRect());
    return {overflow:el.scrollWidth>el.clientWidth+1,overlap:targets.some((t,i)=>i&&t.x<targets[i-1].right-1),
     outside:targets.some(t=>t.width<32||t.right>innerWidth+1||t.y<0||t.bottom>innerHeight+1)};
   });
   assert.deepEqual(layout,{overflow:false,overlap:false,outside:false},'footer at '+width+' '+JSON.stringify(layout));
   if(width===320||width===390)await page.screenshot({path:path.join(temp,'move-'+width+'.png')});
  }
  await page.setViewportSize({width:390,height:820});await page.waitForTimeout(170);
  await click('pickMove');await click('pickerPanelClose');
  assert.deepEqual(await page.evaluate(()=>[...picker.selected.keys()]),['p0','p1']);
  assert.equal((await events()).length,2);
  await page.evaluate(()=>{window.rejected=true;grant=false;Phone.mediaAccess=()=>1});
  await click('pickMove');
  assert.match(await page.locator('.pickShade').textContent(),/只允许访问部分/);
  await click('pickMoveYes');
  assert.match(await page.locator('.pickShade').textContent(),/已保留本次选择/);
  assert.equal(await page.locator('#busy').isVisible(),false);
  await click('pickMoveYes');
  assert.equal(await page.locator('.pickShade').count(),1);
  await click('pickerPanelClose');
  assert.deepEqual(await page.evaluate(()=>[...picker.selected.keys(),picker.dest,picker.tags,picker.sending]),['p0','p1','出游/海边','海风 假期',false]);
  await page.evaluate(()=>{picker.sending=true;pickerPaused();Phone.mediaStart()});
  await page.waitForSelector('.pickTile');
  assert.deepEqual(await page.evaluate(()=>[...picker.selected.keys(),picker.dest,picker.tags,picker.sending]),['p0','p1','出游/海边','海风 假期',false]);
  await page.evaluate(()=>{window.rejected=false;grant=true;Phone.mediaAccess=()=>2});
  await click('pickMove');await click('pickMoveYes');
  assert.deepEqual((await events()).at(-1),['move',9,['p0','p1'],'出游/海边','海风 假期']);
  assert.equal(await page.locator('.picker').count(),0);
  assert.doesNotMatch(await page.locator('main').textContent(),/原文件仍保留/);
  await open();await click('pick:p0');
  await page.evaluate(()=>{window.rejected=true;grant=false});
  await click('pickMove');await click('pickMoveYes');await click('pickCopyInstead');
  assert.deepEqual((await events()).at(-1).slice(0,3),['copy',9,['p0']]);
  await page.evaluate(()=>{window.rejected=false;grant=true});
  await open();await page.evaluate(()=>{for(const item of picker.matches)picker.selected.set(item.id,item);pickFooter()});
  await click('pickMove');assert.equal(await btn('pickMoveYes').count(),0);assert.equal((await events()).length,4);
  await page.evaluate(()=>{picker.selected.clear();pickFooter();goBack();route('home');config.albumActions=false});
  await click('open:1');await click('albumOriginals');assert.match(await page.locator('.sheet').textContent(),/Android 8–10/);
  assert.equal(await page.locator('#fileShade [data-go="close"]').count(),1,'legacy dialog has no redundant cancel');
  await click('albumCheck');assert.equal((await events()).length,4);
  await page.evaluate(()=>{closeLayer();action('trash');Phone.backupWarning=()=>'<b>尚未验证</b>'});
  await click('select');await click('open:4');await click('purge');
  assert.match(await page.locator('.sheet').textContent(),/唯一副本/);
  assert.match(await page.locator('.sheet').textContent(),/<b>尚未验证<\/b>/);
  assert.equal(await page.locator('.sheet b').count(),0,'text is escaped');
  await click('close');await click('cancel');await click('open:4');
  assert.equal(await btn('albumOriginals').count(),0);
  await page.evaluate(()=>{closeLayer();privateView=true;route('home');view(1)});
  assert.equal(await btn('albumOriginals').count(),0);assert.deepEqual(errors,[]);
  console.log('Album originals: scope, mixed batch counts, partial grant, retry, draft, ordinary fallback, backup warnings, Android 8 and four screen sizes passed.');
 }finally{await b.close()}
})().catch(e=>{console.error(e);process.exitCode=1});
