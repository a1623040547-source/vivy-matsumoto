// Same checklist, same one outstanding item after reload, three persisted orders.
import {createRequire} from 'node:module'
import assert from 'node:assert/strict'
const {chromium}=createRequire(import.meta.url)(process.env.PLAYWRIGHT_CORE||'playwright-core')
const browser=await chromium.launch({executablePath:process.env.CHROME,headless:true})
const result={}
try{
  for(const mode of ['group','light','todo']){
    const ctx=await browser.newContext({offline:true,viewport:{width:360,height:740}})
    const p=await ctx.newPage()
    await p.goto(new URL('../examples/fieldkit/index.html',import.meta.url).href)
    const names=await p.locator('#list .row b').allTextContents()
    assert.equal(names.length,9)
    const last=names.at(-1)
    for(const name of names.slice(0,-1))await p.getByRole('checkbox',{name,exact:true}).click()
    await p.locator('[data-sort="'+mode+'"]').click()
    await p.reload()
    const after=await p.locator('#list .row b').allTextContents()
    const box=p.getByRole('checkbox',{name:last,exact:true})
    assert.equal(await box.isChecked(),false)
    assert.equal(await p.locator('#left').innerText(),'1')
    const top=(await box.boundingBox()).y
    let swipes=0
    while((await box.boundingBox()).y>680 && swipes<5){
      await p.mouse.wheel(0,400)
      await p.waitForTimeout(200)
      swipes++
    }
    await box.click()
    assert.equal(await p.locator('#left').innerText(),'0')
    result[mode]={outstanding:last,rank:after.indexOf(last)+1,top,scrolls400px:swipes,completed:true}
    await ctx.close()
  }
  console.log(JSON.stringify(result,null,2))
}finally{await browser.close()}
