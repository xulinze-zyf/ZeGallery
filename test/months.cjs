const {chromium}=require('playwright'),path=require('path'),assert=require('node:assert/strict');
(async()=>{
 const browser=await chromium.launch({headless:true,executablePath:process.env.CHROME||'C:/Program Files/Google/Chrome/Application/chrome.exe'});
 try{
  const page=await browser.newPage({isMobile:true,viewport:{width:390,height:806},hasTouch:true,timezoneId:'Asia/Shanghai'});
  const temp=path.resolve(process.argv[2]||'scratch'),errors=[];
  page.on('pageerror',e=>errors.push(String(e)));page.setDefaultTimeout(3600);
  await page.addInitScript(()=>{
   const when=Date.UTC(2026,0,1,2),newYear=Date.UTC(2025,11,31,16);
   window.testMedia={seq:0,selected:null,files:[
    ['p1','冬天.jpg','camera','相机',when/1000,0,newYear],
    ['v2','冬天.mp4','camera','相机',when/1000,51,newYear-1],
    ['p3','截图.png','shots','截图',when/1000,0,0],
    ['p4','未命名.png','shots','截图',0,0,0],
    ['p5','国庆.jpg','camera','相机',Date.UTC(2025,10,2)/1000,0,Date.UTC(2025,9,1)],
    ['v6','春天.mp4','camera','相机',Date.UTC(2024,4,1)/1000,180,Date.UTC(2024,2,1)],
    ['p7','旧版本.jpg','shots','截图',Date.UTC(2024,2,1)/1000,0]
   ]};
   window.Phone={
    snapshot:()=>JSON.stringify({items:[],folders:[]}),mediaAccess:()=>1,pickerColumns:()=>5,pickerLayout:()=>{},
    mediaStart:()=>{const n=++testMedia.seq;pickerLoading(n);pickerReady(n,testMedia.files.length,1,false)},
    mediaLeave:()=>{},mediaPage:(n,i)=>JSON.stringify(testMedia.files.slice(i,i+400)),
    mediaImport:(n,keys)=>{testMedia.selected=JSON.parse(keys);pickerAccepted();complete('完成')}
   };
  });
  await page.route('https://shiguang.invalid/**',r=>r.request().url().endsWith('.invalid/')?r.fulfill({path:path.join(__dirname,'../assets/index.html'),contentType:'text/html; charset=utf-8'}):r.fulfill({path:path.join(temp,'boat.jpg'),contentType:'image/jpeg'}));
  await page.goto('https://shiguang.invalid/');
  const button=key=>page.locator('[data-go="'+key+'"]').last();
  const click=k=>button(k).click();
  const months=()=>page.evaluate(()=>picker.monthKeys);
  const match=()=>page.evaluate(()=>picker.matches.map(it=>it.id));
  const selected=()=>page.evaluate(()=>[...picker.selected.keys()]);
  await click('choosemedia');await click('months');
  assert.deepEqual(await months(),[202601,202512,202510,202403,0]);
  assert.equal(await page.locator('.monthYear').count(),4);
  assert.equal(await button('month:202601').locator('img').count(),2);
  assert.equal(await button('month:202512').locator('.clip').count(),1);
  assert.match(await button('month:0').innerText(),/日期未知/);
  await page.selectOption('#monthClock','added');
  assert.deepEqual(await months(),[202601,202511,202405,202403,0]);
  assert.equal(await button('month:202601').locator('img').count(),3);
  await page.selectOption('#monthClock','taken');
  await click('pickType:视频');assert.deepEqual(await months(),[202512,202403]);await click('pickType:全部');
  await page.selectOption('#deviceAlbum','shots');assert.deepEqual(await months(),[202601,202403,0]);
  await page.selectOption('#deviceAlbum','');await page.fill('#pickSearch','冬天');assert.deepEqual(await months(),[202601,202512]);
  await page.fill('#pickSearch','无匹配结果');await click('pickReset');
  await click('month:202601');
  assert.deepEqual(await match(),['p3','p1']);assert(await button('newerMonth').isDisabled());
  await click('pick:p1');await click('olderMonth');assert.deepEqual(await match(),['v2']);await click('pick:v2');
  await click('olderMonth');assert.deepEqual(await match(),['p5']);
  await click('newerMonth');await click('close');assert.equal(await page.locator('.chosenCount').count(),2);
  assert.deepEqual(await selected(),['p1','v2']);
  await click('pickReview');assert.deepEqual(await match(),['p1','v2']);
  assert.equal(await page.locator('#pickDate').textContent(),'按勾选顺序','Mixed months must not be labeled with the first item’s added date');
  await click('pickReview');
  assert.equal(await page.locator('#pickDate').textContent(),'无拍摄日期时按添加时间');
  await click('month:0');assert.deepEqual(await match(),['p4']);assert(await button('olderMonth').isDisabled());
  await click('pick:p4');await click('allDates');assert.equal(await page.locator('.pickTile').count(),7);
  await click('months');await click('month:202512');
  await page.selectOption('#deviceAlbum','shots');assert.deepEqual(await match(),[]);await click('months');
  assert.deepEqual(await months(),[202601,202403,0]);await page.selectOption('#deviceAlbum','');
  assert.equal(await page.evaluate(()=>testMedia.selected),null);
  await click('pickSubmit');assert.deepEqual(await page.evaluate(()=>testMedia.selected),['p1','v2','p4']);
  console.log('Month grouping, local new year, capture and added clocks, absent dates, filters, sparse periods, review and manual multi-month import passed');
  await page.evaluate(()=>{
   testMedia.files=Array.from({length:20013},(_,i)=>['p'+(100+i),'Photo '+i+'.jpg','camera','相机',Date.UTC(2026,11-Math.floor(i/95),12)/1000,0,0]);
  });
  await click('choosemedia');await page.waitForSelector('.pickTile');
  await page.evaluate(()=>document.querySelector('#pickScroll').scrollTop=1437);
  await page.waitForTimeout(200);
  const orig=await page.evaluate(()=>document.querySelector('#pickScroll').scrollTop);
  await click('months');await page.waitForSelector('.monthCard');
  assert.equal(await page.locator('.monthCard').count(),211);
  for(const [width,height] of [[320,568],[360,640],[640,360],[740,360],[390,806]]){
   await page.setViewportSize({width,height});await page.waitForTimeout(180);
   const m=await page.evaluate(()=>{
    const text=$('#pickDate'),label=$('.accessChoice'),scroller=$('#pickScroll'),card=$('.monthCard');
    return {fits:text.scrollWidth<=text.clientWidth+1,partial:label.scrollWidth<=label.clientWidth+1,
     first:card.getBoundingClientRect().bottom<=scroller.getBoundingClientRect().bottom+1,
     width:$('.picker').scrollWidth,actual:$('.picker').clientWidth};
   });
   if(width===320||width===640)await page.screenshot({path:path.join(temp,'110-months-'+width+'.png')});
   assert(m.fits&&m.partial&&m.first&&m.width===m.actual,JSON.stringify({width,height,m}));
  }
  await page.waitForTimeout(250);
  assert(await page.locator('.monthArt img[src]').count()<80,'decoded too many offscreen months');
  await page.selectOption('#jumpYear','2017');
  await page.waitForTimeout(160);
  const offset=await page.evaluate(()=>document.querySelector('#pickScroll').scrollTop);assert(offset>1500);
  await page.evaluate(()=>{
   const target=document.querySelector('[data-go="month:201712"]');
   for(const [type,clientY] of [['pointerdown',300],['pointermove',266],['pointerup',299]]){
    target.dispatchEvent(new PointerEvent(type,{isPrimary:true,pointerType:'touch',pointerId:5,button:0,clientX:40,clientY,bubbles:true}));
   }
   target.dispatchEvent(new MouseEvent('click',{detail:1,bubbles:true}));
  });
  assert.equal(await page.locator('.monthCard').count(),211);
  await page.evaluate(()=>{
   // Exercise an unstable implementation of sort for the 95 equal capture
   // dates. The media provider's order is the secondary key.
   window.originalSort=Array.prototype.sort;
   Array.prototype.sort=function(compare){
    if(this.length===95&&this[0]?.bucket)this.reverse();
    return originalSort.call(this,compare);
   };
  });
  await click('month:201712');
  assert.equal((await match()).length,95);
  const order=await page.evaluate(()=>{
   Array.prototype.sort=window.originalSort;
   const rank=new Map(picker.entries.map((e,i)=>[e.id,i]));
   return picker.matches.every((e,i,list)=>!i||rank.get(e.id)>rank.get(list[i-1].id));
  });
  assert(order,'Identical capture times changed the selection order');
  await page.evaluate(()=>document.querySelector('#pickScroll').scrollTop=505);
  await page.waitForTimeout(200);
  const item=await page.evaluate(()=>picker.matches[40].id);
  await click('pick:'+item);await page.evaluate(()=>goBack());
  assert.equal(await page.evaluate(()=>document.querySelector('#pickScroll').scrollTop),offset);
  await click('month:201712');assert.equal(await page.evaluate(()=>document.querySelector('#pickScroll').scrollTop),505);
  await page.evaluate(()=>{pickerPaused();testMedia.files=testMedia.files.filter(i=>!picker.selected.has(i[0]));Phone.mediaStart('',false)});
  await page.waitForSelector('[data-go="usePartial"]');
  assert.deepEqual(await selected(),[item]);await click('usePartial');
  await page.waitForSelector('.pickTile');
  assert.deepEqual(await selected(),[]);assert.equal((await match()).length,94);
  await page.evaluate(()=>goBack());await page.evaluate(()=>goBack());
  assert.equal(await page.evaluate(()=>document.querySelector('#pickScroll').scrollTop),orig);
  await page.setViewportSize({width:320,height:600});await page.evaluate(()=>{dark=true;applyTheme()});await click('months');
  assert(await page.locator('.picker').evaluate(el=>el.scrollWidth===el.clientWidth));
  await page.screenshot({path:path.join(temp,'months-dark.png')});
  await click('month:202612');assert(await page.locator('.picker').evaluate(el=>el.scrollWidth===el.clientWidth));
  assert.deepEqual(errors,[]);
  console.log('20,013 entries, 211 periods, lazy previews, year jump, accidental tap, native back, positions, reduced permissions, narrow screen and dark mode passed');
 }finally{await browser.close()}
})().catch(e=>{console.error(e);process.exitCode=1})
