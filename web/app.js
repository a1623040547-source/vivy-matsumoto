'use strict';
const $=id=>document.getElementById(id);
const all=selector=>Array.from(document.querySelectorAll(selector));
const el=(tag,txt,cls)=>{
  const node=document.createElement(tag);
  if(txt!=null) node.textContent=txt;
  if(cls) node.className=cls;
  return node;
};
const text=(id,txt)=>{$(id).textContent=txt||''; $(id).hidden=!txt};
const statuses={working:'制作中',repair:'正在改版',review:'等你看看',paused:'已暂停',done:'已定稿',blocked:'需要确认'};
const titles={working:'正在制作邀请卡',repair:'再试一种做法',review:'这版怎么样？',paused:'随时可以继续',done:'邀请卡已选好',blocked:'这里还不确定'};
const origins={choice:'你的选择',note:'你的想法',observation:'使用观察'};
let createAttempt, state={projects:[]}, currentId, pending=false, epoch=0, timer, prev='', lastMemory='', lastProjects='';
const project=()=>state.projects.find(x=>x.id===currentId);
const opened=()=>document.querySelector('dialog[open]');
const svgUrl=svg=>'data:image/svg+xml;charset=utf-8,'+encodeURIComponent(svg);
function notify(msg){
  clearTimeout(timer);
  (opened()||document.body).append($('notice'));
  text('notice',msg);
  timer=setTimeout(()=>text('notice',''),4000);
}
function showDialog(id){
  render();
  if(!$(id).open) $(id).showModal();
}
all('dialog').forEach(d=>{
  d.querySelector('[data-close]').onclick=()=>d.close();
  d.addEventListener('close',()=>{text('notice',''); document.body.append($('notice'))});
  d.addEventListener('click',e=>{
    if(e.target!==d) return;
    const b=d.getBoundingClientRect();
    if(e.clientX<b.left||e.clientX>b.right||e.clientY<b.top||e.clientY>b.bottom) d.close();
  });
});
const imageOf=p=>p?.variants.find(x=>x.key===p.selected)||p?.variants[0];
function renderProject(p){
  $('workspace').hidden=!p;
  $('empty').hidden=!!p;
  if(!p){prev='';return}
  const stamp=JSON.stringify(p);
  if(prev===stamp)return;
  prev=stamp;
  const {status,variants,choice}=p, selected=imageOf(p);
  const selectable=['review','done'].includes(status)&&variants.length>0;
  const paused=status==='paused'||status==='blocked';
  $('workspace').dataset.state=status;
  text('goal',p.goal);text('round','第 '+p.round+' 版');
  text('message',p.message);text('stage',statuses[status]);text('question',titles[status]);
  text('next',p.next&&p.next!==p.message?p.next:'');
  text('preference',p.preference);text('compareTitle',p.question||'哪一版更合心意？');
  $('pauseBtn').hidden=!['working','repair','review','paused','blocked'].includes(status);
  $('pauseIcon').setAttribute('href',paused?'#play':'#pause');text('pauseText',status==='blocked'?'重试':paused?'继续':'暂停');
  $('pauseBtn').dataset.action=paused?'resume':'pause';
  $('download').disabled=!selected;
  $('paper').hidden=$('expand').hidden=!selected;
  document.querySelector('.caption').hidden=!selected;
  text('waiting',!selected?statuses[status]:'');
  if(selected){
    const url=svgUrl(selected.svg);
    if($('card').getAttribute('src')!==url){
      $('card').src=url;$('bigCard').src=url;
    }
    $('card').alt=$('bigCard').alt=p.goal+' · '+selected.name;
    text('edition',selected.key+'  /  '+selected.name);
  }
  $('feedback').hidden=!selectable;
  document.querySelector('[data-action=good]').hidden=status!=='review';
  $('undo').hidden=!choice||!selectable;
  text('undoLabel',choice==='skip'?'撤回跳过':'撤回偏好，保留预览');
  $('compare').hidden=!selectable||variants.length<2;
  $('skip').hidden=choice==='skip';
  $('variants').replaceChildren(...variants.map(v=>{
    const button=el('button',null,'variant');
    const img=el('img'),caption=el('span');
    img.src=svgUrl(v.svg);img.alt='';
    caption.append(el('b',v.key),v.name);
    button.setAttribute('aria-pressed',String(v.key===p.selected));
    button.onclick=()=>post('pick',{choice:v.key});
    button.append(img,caption);
    return button;
  }));
  const failed=p.checks.filter(c=>!c.passed);
  text('count',p.checks.length?(failed.length?failed.length+' 项未通过':p.checks.length+' 项通过'):'暂无结果');
  $('count').classList.toggle('fail',failed.length>0);
  $('checks').replaceChildren(...p.checks.map(c=>{
    const li=el('li'),col=el('div');
    col.append(el('strong',c.name),el('p',c.detail));
    li.append(el('span',c.passed?'通过':'未通过',c.passed?'flag':'flag fail'),col);return li;
  }));
  if(!p.checks.length)$('checks').append(el('li','还没有验证记录。'));
  text('recent',p.history.length?p.history.length+' 条':'暂无记录');
  $('events').replaceChildren(...p.history.map(h=>{
    const li=el('li');li.append(el('time',h.time),el('span',h.text));return li;
  }));
}
function render(){
  if(!project())currentId=state.projects[0]?.id;
  renderProject(project());
  const list=JSON.stringify(state.projects.map(p=>[p.id,p.revision,currentId]));
  if(list!==lastProjects){
    lastProjects=list;
    $('projectList').replaceChildren(...state.projects.map(p=>{
      const btn=el('button'),v=imageOf(p),label=el('div');
      if(v){const thumb=el('img');thumb.src=svgUrl(v.svg);thumb.alt='';btn.append(thumb)}
      label.append(el('div',p.goal),el('small',statuses[p.status]+' · 第 '+p.round+' 版'));
      btn.append(label);btn.setAttribute('aria-pressed',String(currentId===p.id));
      btn.onclick=()=>{currentId=p.id;$('projects').close();render()};return btn;
    }));
    if(!state.projects.length)$('projectList').append(el('p','暂无项目，先新建一张邀请卡。'));
  }
  const m=state.memory,stamp=JSON.stringify(m);
  if(!m||stamp===lastMemory)return;
  lastMemory=stamp;
  $('remember').checked=!!m.enabled;
  $('noteForm').hidden=!m.enabled;
  $('clear').hidden=!m.items.length;
  text('summary',m.summary);text('confidence',m.confidence);
  text('evaluation',m.evaluation);text('updated',m.updated?'更新于 '+m.updated:'');
  $('records').replaceChildren(...m.items.map(item=>{
    const li=el('li'),body=el('div'),forget=el('button','删除','link');
    body.append(el('small',(origins[item.kind]||'记录')+' · '+item.time),el('div',item.text));
    forget.onclick=()=>post('forget',{item:item.id});
    li.append(body,forget);return li;
  }));
  if(!m.items.length)$('records').append(el('li','暂无记录。'));
}
let versionTag='';
async function request(body){
  if(body)versionTag='';
  const res=await fetch(body?'/api/action':'/api/state',body?{
    method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(body)
  }:{cache:'no-store',headers:{'X-Matsumoto-Version':versionTag}});
  if(res.status===204)return state;
  const result=await res.json();
  if(!res.ok||!Array.isArray(result.projects)) throw Error(result.error||'操作未完成，请刷新后再试。');
  if(!body)versionTag=res.headers.get('X-Matsumoto-Version')||'';
  return result;
}
async function poll(){
  const version=epoch;
  try{
    const result=await request();
    if(version!==epoch||pending)return;
    state=result;
    text('connected','');render();
  }catch{
    if(epoch===version)text('connected','暂时无法同步，正在重连…');
  }finally{setTimeout(poll,1000)}
}
async function post(action,extra={}){
  if(pending)return;
  const body={action,...extra};
  if(action==='create'){
    if(createAttempt?.goal!==body.goal)createAttempt={goal:body.goal,id:crypto.randomUUID?.()||Array.from(crypto.getRandomValues(new Uint8Array(16)),n=>n.toString(16).padStart(2,'0')).join('')};
    body.requestId=createAttempt.id;
  }
  if(!['create','note','remember','forget','clear'].includes(action)){
    const p=project();if(!p)return;
    body.id=p.id;body.revision=p.revision;
  }
  pending=true;epoch++;
  try{
    state=await request(body);
    if(action==='create'){
      createAttempt=null;currentId=state.projects[0]?.id;$('idea').value='';$('creation').close();
      window.scrollTo(0,0);
    }
    if(action==='note')$('note').value='';
    text('connected','');render();
  }catch(err){
    notify(err instanceof TypeError || err instanceof SyntaxError ? '连接中断，结果未确认，恢复后请核对制作记录' : err.message||'未能提交，请检查连接。');
    lastMemory='';render();
  }finally{pending=false;epoch++}
}
$('createBtn').onclick=$('start').onclick=()=>showDialog('creation');
$('projectsBtn').onclick=()=>showDialog('projects');
$('prefsBtn').onclick=()=>showDialog('prefs');
$('expand').onclick=()=>showDialog('large');
$('remember').onchange=e=>{const enabled=e.target.checked;e.target.checked=!enabled;post('remember',{enabled})};
$('clear').onclick=()=>{if(confirm('清空所有偏好记录？此操作无法撤销。'))post('clear')};
$('noteForm').onsubmit=e=>{e.preventDefault();const value=$('note').value.trim();if(value)post('note',{text:value})};
$('createForm').onsubmit=e=>{e.preventDefault();const goal=$('idea').value.trim();if(goal)post('create',{goal})};
$('workspace').addEventListener('click',e=>{
  const action=e.target.closest('[data-action]')?.dataset.action;
  if(action)post(action);
});
$('download').onclick=()=>{
  const p=project(),v=imageOf(p);if(!v)return;
  const url=URL.createObjectURL(new Blob([v.svg],{type:'image/svg+xml;charset=utf-8'}));
  const a=el('a');a.href=url;a.download='Matsumoto-'+p.round+'-'+v.key+'.svg';
  document.body.append(a);a.click();a.remove();
  setTimeout(()=>URL.revokeObjectURL(url),30000);
};
poll();
