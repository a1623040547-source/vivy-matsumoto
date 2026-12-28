// Force the worker's renderer to fail in a disposable process. No production flags.
const {chromium}=require(process.env.PLAYWRIGHT_CORE||'playwright-core')
const fs=require('node:fs'),os=require('node:os'),path=require('node:path')
const {spawn}=require('node:child_process')
const assert=require('node:assert/strict')
const tmp=fs.mkdtempSync(path.join(os.tmpdir(),'matsumoto-recovery-'))
const server=spawn('python3',['-B','-c',`
import sys,runpy,cards
real=cards.render
def flaky(*args):
    if not __import__('pathlib').Path(sys.argv[-1]+'.ok').exists():
        raise RuntimeError('intentional fault')
    return real(*args)
cards.render=flaky
runpy.run_path('matsumoto.py',run_name='__main__')
`,'--port','0','--db',path.join(tmp,'test.sqlite')],{stdio:['ignore','pipe','inherit']})
;(async()=>{
  let browser
  try{
    const base=(await new Promise(resolve=>server.stdout.once('data',resolve))).toString().trim()
    browser=await chromium.launch({executablePath:process.env.CHROME,headless:true})
    const page=await browser.newPage()
    page.setDefaultTimeout(9500)
    await page.goto(base)
    await page.waitForSelector('[data-state=blocked]')
    assert.equal(await page.locator('#pauseText').textContent(),'重试')
    fs.writeFileSync(path.join(tmp,'test.sqlite.ok'),'ready')
    await page.locator('#pauseBtn').click()
    await page.waitForSelector('[data-state=review]')
    assert.equal(await page.locator('#count').innerText(),'3 项通过')
    assert.equal(await page.locator('#variants button').count(),3)
    console.log('PASS renderer failure x3 → blocked → manual retry → verified three candidates')
  }finally{
    if(browser)await browser.close()
    server.kill()
  }
})().catch(e=>{console.error(e);process.exitCode=1})
