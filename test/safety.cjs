const {chromium}=require('playwright'),path=require('path'),assert=require('assert/strict');
(async()=>{
 const browser=await chromium.launch({headless:true,executablePath:process.env.CHROME||'C:/Program Files/Google/Chrome/Application/chrome.exe'});
 const dir=path.resolve(process.argv[2]||'scratch'),base='https://shiguang.invalid/',errors=[];
 const page=await browser.newPage({isMobile:true,hasTouch:true,viewport:{width:360,height:720}});
 try{
  page.on('pageerror',e=>errors.push(e.message));page.setDefaultTimeout(3500);
  await page.addInitScript(()=>{
   const cfg={version:'1.9.0',columns:3,locked:false,privateView:false,dark:false,hasPrivate:true};
   const data={folders:[],items:Array.from({length:16},(_,i)=>({id:i+1,name:i===0?'<风景>.jpg':'样例'+i+'.jpg',time:Date.now()-i*3000,albums:[],size:12562400,type:i===14?'视频':'图片',liked:false,trash:i===15}))};
   const stats={free:4105280064};
   window.mock={cfg,stats,exports:[],restores:0,cancel:0,clears:0};
   window.Phone={
    options:()=>JSON.stringify(cfg),snapshot:()=>JSON.stringify(data),safety:()=>JSON.stringify(stats),
    inspect:z=>{inspectionStart(z);inspectionProgress(2,16)},endInspection:()=>mock.cancel++,
    save:id=>{mock.exports.push(id);waiting(true);setTimeout(()=>backupSaved(id===-1),15)},
    restore:()=>mock.restores++,clearPickHistory:()=>{mock.clears++;clearedHistory(true)},
    protection:(name,on)=>{cfg[name]=on;protectionChanged(true)},setLock:on=>{cfg.locked=on;lockChanged(true)},
    layout:(c,d)=>{cfg.dark=d;cfg.columns=c}
   };
  });
  await page.route(base+'**',r=>new URL(r.request().url()).pathname==='/'?
   r.fulfill({path:path.join(__dirname,'../assets/index.html'),contentType:'text/html;charset=utf-8'}):
   r.fulfill({path:path.join(dir,'boat.jpg'),contentType:'image/jpeg'}));
  await page.goto(base);
  const by=id=>page.locator('[data-go="'+id+'"]').last(),tap=id=>by(id).tap();
  const see=async t=>assert((await page.locator('.sheet').innerText()).includes(t),t);
  const fits=async()=>assert(await page.locator('.sheet').evaluate(e=>e.scrollWidth<=e.clientWidth),'horizontal overflow');
  const done=value=>page.evaluate(x=>inspectionDone(x),value);
  await tap('settings');await tap('safety');await see('还没有完整备份记录');
  await page.screenshot({path:path.join(dir,'safety.png')});await fits();
  await tap('inspectLocal');await see('已核对 2 / 16');await tap('safety');
  await done(null);await see('数据安全中心');assert.equal(await page.evaluate(()=>mock.cancel),1);
  await tap('inspectLocal');await done({total:18,bytes:10,missing:1,damaged:2,unreadable:0,issues:[1,16]});
  await see('3 项原件需要处理');await see('<风景>.jpg');assert.equal(await page.locator('.issue').count(),2);
  await tap('verifyAgain');await done(null);await see('备份未通过验证');await tap('verifyAgain');
  await done({total:6,bytes:600,latest:false,missing:0,damaged:0,unreadable:0,issues:[]});await see('不能据此确认');
  await tap('safety');await tap('backup');await tap('backupOrdinary');await see('不会更新完整备份记录');
  await tap('ordinaryYes');await page.waitForSelector('[data-go="verifyBackup"]');await see('普通图库备份待验证');await tap('safety');
  await tap('backup');await tap('backupFull');await see('隐私收藏');await tap('backupYes');
  await page.waitForSelector('[data-go="verifyBackup"]');await tap('verifyBackup');
  await page.evaluate(()=>Object.assign(mock.stats,{matched:Date.now(),same:true,exported:Date.now(),verified:Date.now(),checked:Date.now(),current:true}));
  await done({total:16,bytes:120,latest:true,missing:0,damaged:0,unreadable:0,issues:[]});
  await see('ZIP 指纹一致');await tap('safety');await see('上次完整备份已验证');
  assert.deepEqual(await page.evaluate(()=>[mock.exports,mock.restores]),[[-2,-1],0]);
  await page.evaluate(()=>{mock.stats.same=false;safetyCenter()});await see('图库已有变化');
  await page.evaluate(()=>{mock.stats.verifyFailed=Date.now();safetyCenter()});await see('最近一次验证未通过');
  await tap('restore');await tap('verifyBackup');await page.evaluate(()=>inspectionAway());
  assert.equal(await page.locator('.sheet').count(),0);assert.equal(await page.evaluate(()=>mock.restores),0);
  await tap('settings');await tap('safety');await tap('restore');await tap('restoreYes');assert.equal(await page.evaluate(()=>mock.restores),1);
  await tap('settings');await tap('protection');await tap('shield');await tap('outgoingCheck');await tap('lock');
  assert.deepEqual(await page.evaluate(()=>[mock.cfg.shield,mock.cfg.outgoingCheck,mock.cfg.locked]),[true,true,true]);
  await tap('clearPickHistory');await tap('protection');assert.equal(await page.evaluate(()=>mock.clears),0);
  await tap('clearPickHistory');await tap('confirmClearPick');assert.equal(await page.evaluate(()=>mock.clears),1);
  await tap('close');await tap('settings');await tap('dark');await tap('safety');
  await page.setViewportSize({width:320,height:600});await fits();
  await page.evaluate(()=>{Object.assign(mock.stats,{same:true,verifyFailed:0});safetyCenter()});
  await page.screenshot({path:path.join(dir,'safety-night.png')});
  await by('protection').click();await fits();await page.screenshot({path:path.join(dir,'protection.png')});
  await page.setViewportSize({width:390,height:852});
  await page.evaluate(()=>{dark=false;applyTheme(true);safetyCenter()});
  await page.screenshot({path:path.join(dir,'center-preview.png')});
  await tap('protection');
  await page.screenshot({path:path.join(dir,'protection-preview.png')});
  assert.deepEqual(errors,[]);
  console.log('Safety center, cancel, background, private-safe diagnostics, scoped exports, latest or stale records, restore separation, privacy controls, small screen and dark mode passed.');
 }catch(e){console.error(errors,await page.locator('body').innerText());throw e}finally{await browser.close()}
})().catch(e=>{console.error(e);process.exitCode=1})
