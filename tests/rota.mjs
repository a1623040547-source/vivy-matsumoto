import {createRequire} from 'node:module'
import {readFileSync} from 'node:fs'
import {resolve} from 'node:path'
import {pathToFileURL} from 'node:url'
import assert from 'node:assert/strict'
import {verify} from './rota_oracle.mjs'
const {chromium}=createRequire(import.meta.url)(process.env.PLAYWRIGHT_CORE||'playwright-core')
const browser=await chromium.launch({executablePath:process.env.CHROME,headless:true})
const path=process.argv[2]||'examples/rota/rota.html'
const baseline=process.argv.includes('--baseline')
try{
  for(const timezoneId of ['UTC','Asia/Shanghai','America/Los_Angeles']){
    const p=await browser.newPage({timezoneId,offline:true,viewport:{width:320,height:740}})
    const errors=[]
    p.on('request',r=>{if(!r.url().startsWith('file:'))errors.push('external request')})
    p.on('pageerror',e=>errors.push(e.message))
    await p.clock.setFixedTime(new Date('2026-03-04T12:00:00Z'))
    if(baseline){await p.goto(pathToFileURL(resolve(path)).href);await p.setContent(readFileSync(path,'utf8'))}
    else await p.goto(pathToFileURL(resolve(path)).href)
    p.setDefaultTimeout(3000)
    const names=['Bea','Cam','Ana']
    const add=async n=>{await p.fill('#vName',n);await p.click('#addV')}
    const off=async d=>{await p.fill('#uDate','2026-03-0'+d);await p.click('#addU')}
    const read=()=>p.locator('#rotaRow td').evaluateAll(cells=>cells.map(c=>c.classList.contains('gap')?-1:['Bea','Cam','Ana'].indexOf(c.firstChild.textContent.trim())))
    for(const n of names)await add(n)
    for(let d=4;d<=8;d++)await off(d)
    await p.click('#planBtn')
    const week=await read()
    const width=await p.evaluate(()=>document.documentElement.scrollWidth)
    if(!baseline && timezoneId==='UTC')await p.screenshot({path:'evidence/live/phone.png',fullPage:true})
    await p.reload()
    if(baseline) await p.setContent(readFileSync(path,'utf8'))
    assert.deepEqual(await read(),week)
    await p.locator('.vol-name').nth(week[0]).click()
    await off(2)
    const stale=(await read())[0]===week[0]
    console.log({timezoneId,width,week,stale,errors})
    if(!baseline){
      verify(['1111111','1111111','1100000'],week)
      assert.equal(stale,false)
      assert.equal(width,320)
      await p.locator('.select').nth(2).focus()
      await p.keyboard.press('Enter')
      assert.equal(await p.locator('#unavTitle').innerText(),'Ana')
      const before=await p.locator('.x').count()
      await p.locator('.x').first().focus()
      await p.keyboard.press('Space')
      assert.equal(await p.locator('.x').count(),before-1)
      for(const i of [0,1,2]){
        await p.locator('.select').nth(i).click()
        if(!await p.locator('[data-rm="2026-03-02"]').count())await off(2)
      }
      await p.click('#planBtn')
      assert.equal((await read())[0],-1)
      assert.deepEqual(errors,[])
    }
    await p.close()
  }
}finally{await browser.close()}
