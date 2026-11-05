(function () {
  'use strict';
  const config = window.linuxDoPage;
  if (!config || window.linuxDoReaderBound) return;
  window.linuxDoReaderBound = true;
  let sequence = 0, activePanel = null, panelVersion = 0;
  const requests = new Map(), pendingPosts = new Set();
  const toast = message => window.showDocToast?.(message);
  function avatarInitial(username) {
    return typeof username==='string' && username.trim() ? Array.from(username)[0] : '?';
  }
  function avatarFailed(avatar) {
    const fallback=avatar.nextElementSibling;
    if(!fallback?.matches('.boost-initial'))return;
    fallback.hidden=false;avatar.remove();
  }
  // Capture also covers images inserted by pagination and operation patches.
  document.addEventListener('error',e=>{
    if(e.target.matches?.('img[data-user-avatar]'))avatarFailed(e.target);
  },true);
  function checkAvatars(root) {
    root.querySelectorAll('img[data-user-avatar]').forEach(avatar=>{
      if(avatar.complete && !avatar.naturalWidth)avatarFailed(avatar);
    });
  }
  function call(action, postId, input = {}) {
    return new Promise(resolve => {
      const id = String(++sequence);
      requests.set(id, resolve);
      if (!window.intellijBridge?.readerAction) { requests.delete(id); resolve({error:'操作尚未就绪'}); return; }
      window.intellijBridge.readerAction(config.key, id, action, String(postId || 0), input);
    });
  }
  window.linuxDoReaderResult = function(key, id, result) {
    if (key !== config.key) return;
    const finish = requests.get(id); requests.delete(id);
    if (result.html) window.linuxDoPagination?.patch(result.html);
    if (result.topic) Object.assign(config, result.topic);
    refreshTools();
    if (result.topicUnavailable) { document.querySelectorAll('.floor-actions button,.floor-actions [onclick],.topic-reply-button').forEach(el=>{el.disabled=true;el.removeAttribute('onclick');});toast(result.message); }
    finish?.(result);
  };
  function button(label, action, enabled = true) {
    const b = document.createElement('button'); b.type='button'; b.textContent=label; b.className='topic-nav-button';
    b.onclick=action; b.disabled=!enabled; return b;
  }
  function panel(title) {
    tools.open=false;
    activePanel?.remove(); panelVersion++;
    const box = document.createElement('section'); box.className='topic-reader-panel'; box.setAttribute('aria-label',title);
    const heading = document.createElement('strong'); heading.textContent=title;
    const close=button('关闭',()=>{box.remove(); activePanel=null; panelVersion++;});
    box.append(heading,close); document.body.append(box); activePanel=box; return box;
  }
  function text(box, message) { const p=document.createElement('p'); p.textContent=message; box.append(p); return p; }
  function field(box, label, value='', type='text') {
    const wrap=document.createElement('label'); wrap.textContent=label;
    const input=document.createElement('input'); input.type=type; input.value=value; wrap.append(input); box.append(wrap); return input;
  }
  function finish(result) { toast(result.error || result.message || '操作已完成'); }
  async function mutate(post, action, input={}) {
    const id=post.dataset.postId;
    if (pendingPosts.has(id)) return;
    pendingPosts.add(id); post.classList.add('post-operation-pending');
    const controls=[...post.querySelectorAll('button,input,select,textarea')].map(control=>({control,disabled:control.disabled}));
    controls.forEach(({control})=>control.disabled=true);
    try { const result=await call(action,id,input);finish(result); return result; }
    finally { pendingPosts.delete(id); post.classList.remove('post-operation-pending');controls.forEach(({control,disabled})=>{if(control.isConnected)control.disabled=disabled;}); }
  }
  window.toggleLikeUi = function(el, postId, like) {
    const post=el.closest('.post-entry'); if (!post || pendingPosts.has(String(postId))) return;
    // No eager text replacement: authoritative success/failure patches only this post's actions.
    mutate(post,'like',{like});
  };
  const boostDrafts=new Map();
  const boostActionReads=new Map();
  const boostFlagDrafts=new Map();
  function collapseBoostActions(){
    document.querySelectorAll('.boost-expand').forEach(b=>b.setAttribute('aria-expanded','false'));
    document.querySelectorAll('.boost-bubble-actions').forEach(b=>b.hidden=true);
  }
  async function readBoostActions(post,id){
    const key=post.dataset.postId+':'+id;
    if(boostActionReads.has(key))return boostActionReads.get(key);
    const request=call('boostActionsInfo',post.dataset.postId,{boostId:Number(id)});
    boostActionReads.set(key,request);
    try{return await request;}finally{boostActionReads.delete(key);}
  }
  function expandBoost(control){
    const post=control.closest('.post-entry'),id=control.dataset.boostExpand;
    if(pendingPosts.has(post.dataset.postId))return;
    const opened=control.getAttribute('aria-expanded')==='true';collapseBoostActions();if(opened)return;
    closeBoost();const current=()=>post.querySelector('.boost-bubble[data-boost-id="'+id+'"]');
    const show=()=>{const bubble=current();bubble?.querySelector('.boost-expand')?.setAttribute('aria-expanded','true');if(bubble?.querySelector('.boost-bubble-actions'))bubble.querySelector('.boost-bubble-actions').hidden=false;return bubble;};
    const flag=show()?.querySelector('[data-boost-flag]');
    if(flag){
      flag.hidden=false;flag.disabled=!config.loggedIn||flag.dataset.boostCanFlag==='false';
      flag.title=!config.loggedIn?'请先登录':flag.dataset.boostFlagged==='true'?'已举报，等待论坛处理':flag.disabled?'服务器未允许举报此 Boost':'举报此 Boost';
      // Opening the form is a read; unknown permissions never authorize submission.
    }
  }
  async function reportBoost(post,id){
    closeBoost();collapseBoostActions();
    const draftKey=post.dataset.postId+':'+id,box=panel('举报 Boost · #'+post.dataset.postNumber),version=panelVersion;
    const status=text(box,'正在读取 Boost 举报权限…');status.setAttribute('role','status');
    const result=await readBoostActions(post,id);if(version!==panelVersion)return;
    if(result.error){status.textContent=result.error;box.append(button('重新读取',()=>reportBoost(post,id)));return;}
    const flag=post.querySelector('[data-boost-flag="'+id+'"]');
    if(flag){flag.dataset.boostCanFlag=String(!!result.canFlag&&!!result.types?.length&&!result.readOnly&&!result.flagged);flag.dataset.boostFlagged=String(!!result.flagged);}
    text(box,'举报对象：@'+result.username+' 的这条 Boost');
    const select=document.createElement('select');select.setAttribute('aria-label','Boost 举报原因');
    result.types?.forEach(type=>{const option=document.createElement('option');option.value=String(type.id);option.textContent=type.name;select.append(option);});box.append(select);
    const message=document.createElement('textarea');message.maxLength=4000;message.setAttribute('aria-label','Boost 举报说明');box.append(message);
    const explanation=text(box,'');status.textContent=result.readOnly?'论坛处于只读状态':result.flagged?'已举报，等待论坛处理':'填写原因后确认提交';
    const draft=boostFlagDrafts.get(draftKey);if(draft){if([...select.options].some(o=>o.value===draft.type))select.value=draft.type;message.value=draft.message;}
    let busy=false,done=false,blocked=false;
    const submit=button('确认举报 Boost',async()=>{
      if(submit.disabled)return;busy=true;update();status.textContent='正在提交…';
      const outcome=await mutate(post,'boostFlag',{boostId:Number(id),type:Number(select.value),message:message.value});
      busy=false;if(version!==panelVersion)return;
      if(!outcome){update();return;}
      if(outcome.error){status.textContent=outcome.error;blocked=outcome.unconfirmed===true;if(blocked)box.append(button('在网页核对',()=>window.intellijBridge?.handleLinkClick('https://linux.do/t/'+config.topic+'/'+post.dataset.postNumber)));update();return;}
      if(outcome.cancelled){status.textContent='已取消，说明已保留';update();return;}
      done=true;boostFlagDrafts.delete(draftKey);status.textContent=outcome.message;update();
    });
    function update(){
      const type=result.types?.find(t=>String(t.id)===select.value);
      explanation.textContent=type?(type.description||'选择举报原因')+(type.requireMessage?'（必须填写说明）':''):result.flagged?'已举报，等待论坛处理':'服务器未提供可用的 Boost 举报原因';
      select.disabled=message.disabled=busy||done;
      submit.disabled=busy||done||blocked||result.readOnly||!type||(type.requireMessage&&!message.value.trim());
    }
    const saveDraft=()=>{boostFlagDrafts.set(draftKey,{type:select.value,message:message.value});update();};
    select.onchange=message.oninput=saveDraft;box.append(submit);update();
  }
  let boostPopover=null, boostEmojiRules=null;
  const graphemes=new Intl.Segmenter(undefined,{granularity:'grapheme'});
  function boostStats(raw,rules=boostEmojiRules){
    let emoji=0;
    const names=new Set(rules?.emojiNames||[]),denied=new Set(rules?.deniedEmoji||[]),toned=new Set(rules?.tonedEmoji||[]);
    const replaced=raw.trim().replace(/:[a-z0-9_+-]+(?::t\d)?:/g,code=>{
      const name=code.slice(1,-1).replace(/:t\d$/,'');
      if(names.has(name)){emoji++;return '\uFFFC';}return code;
    });
    const clusters=[...graphemes.segment(replaced)];
    for(const {segment} of clusters){
      const normalized=segment.replace(/\uFE0F/g,''),base=normalized.replace(/[\u{1F3FB}-\u{1F3FF}]/gu,'');
      let name=rules?.emojiUnicode?.[normalized];
      if(!name && base!==normalized && toned.has(rules?.emojiUnicode?.[base]))name=rules.emojiUnicode[base];
      name=name?.replace(/:t\d$/,'');if(name&&!denied.has(name))emoji++;
    }
    return {visible:clusters.length,emoji};
  }
  window.linuxDoBoostStats=boostStats;
  function closeBoost(){
    if(!boostPopover)return;
    boostDrafts.set(boostPopover.id,boostPopover.input.value);
    const anchor=boostPopover.post;
    boostPopover.box.remove();boostPopover=null;
    anchor.querySelector('[data-boost-open]')?.focus({preventScroll:true});
  }
  function positionBoost(){
    if(!boostPopover)return;
    const {box,post}=boostPopover,r=post.getBoundingClientRect();
    if(!post.isConnected||r.bottom<0||r.top>innerHeight){closeBoost();return;}
    const anchor=post.querySelector('[data-boost-open]')?.getBoundingClientRect()||r;
    box.style.left=Math.max(8,Math.min(innerWidth-box.offsetWidth-8,anchor.right-box.offsetWidth))+'px';
    const bottom=document.querySelector('.topic-navigation')?.getBoundingClientRect().top||innerHeight;
    box.style.top=Math.max(8,Math.min(bottom-box.offsetHeight-8,anchor.top-box.offsetHeight-8))+'px';
  }
  async function openBoost(post){
    if(pendingPosts.has(post.dataset.postId))return;
    closeBoost();
    const id=post.dataset.postId,box=document.createElement('section');
    box.className='boost-popover';box.setAttribute('role','dialog');box.setAttribute('aria-label','Boost · #'+post.dataset.postNumber);
    const heading=document.createElement('strong');heading.textContent='Boost · #'+post.dataset.postNumber;
    const input=document.createElement('input');input.type='text';input.className='boost-input';input.setAttribute('aria-label','Boost 内容');input.placeholder='最多 16 字符、5 个表情';input.value=boostDrafts.get(id)||'';
    const counter=document.createElement('span');counter.className='boost-counter';
    const status=document.createElement('p');status.className='boost-status';status.setAttribute('role','status');status.textContent='正在读取服务器权限…';
    const emojis=document.createElement('div');emojis.className='boost-emoji-picker';emojis.setAttribute('aria-label','表情选择');
    let allowed=false,busy=false,composing=false;
    const send=button('发送',submit),cancel=button('取消',closeBoost);
    const controls=document.createElement('div');controls.className='boost-controls';controls.append(counter,send,cancel);
    box.append(heading,input,emojis,controls,status);document.body.append(box);
    const popup={id,box,input,post};boostPopover=popup;
    function update(){
      const count=boostStats(input.value);counter.textContent=count.visible+'/16 · '+count.emoji+'/5 表情';
      send.disabled=busy||!allowed||!boostEmojiRules||!input.value.trim()||count.visible>16||count.emoji>5;
      input.disabled=busy;emojis.querySelectorAll('button').forEach(b=>b.disabled=busy);positionBoost();
    }
    for(const emoji of ['👍','❤️','🎉','🚀','😊','👏','🤝','😂']){
      const choice=button(emoji,()=>{const start=input.selectionStart,end=input.selectionEnd;input.setRangeText(emoji,start,end,'end');input.focus();update();});
      choice.setAttribute('aria-label','插入 '+emoji);emojis.append(choice);
    }
    input.oninput=()=>{boostDrafts.set(id,input.value);update();};
    input.addEventListener('compositionstart',()=>composing=true);
    input.addEventListener('compositionend',()=>{composing=false;update();});
    input.onkeydown=e=>{if(e.key==='Enter'&&!e.isComposing&&!composing&&e.keyCode!==229){e.preventDefault();submit();}};
    async function submit(){
      if(send.disabled||composing||pendingPosts.has(id))return;
      busy=true;status.textContent='正在发送…';update();
      const result=await mutate(post,'boostSend',{raw:input.value.trim()});
      busy=false;
      if(!result?.error){boostDrafts.delete(id);if(boostPopover===popup){input.value='';closeBoost();boostDrafts.delete(id);}return;}
      if(boostPopover!==popup)return;
      status.textContent=result.error;update();
    }
    update();input.focus();
    const result=await call('boostInfo',id);
    if(boostPopover!==popup)return;
    if(result.error){status.textContent=result.error;return;}
    boostEmojiRules=result;allowed=result.allowed===true;
    status.textContent=allowed?'Enter 发送 · Esc 关闭':'服务器未允许发送 Boost，或您已 Boost 此楼层';update();
  }
  document.addEventListener('click',e=>{
    const expand=e.target.closest('[data-boost-expand]'),flag=e.target.closest('[data-boost-flag]');
    if(expand&&!expand.disabled){expandBoost(expand);return;}
    if(flag&&!flag.disabled){reportBoost(flag.closest('.post-entry'),flag.dataset.boostFlag);return;}
    const open=e.target.closest('[data-boost-open]'),remove=e.target.closest('[data-boost-delete]');
    if(open){openBoost(open.closest('.post-entry'));return;}
    if(remove){closeBoost();mutate(remove.closest('.post-entry'),'boostDelete',{boostId:remove.dataset.boostDelete});return;}
    if(boostPopover&&!boostPopover.box.contains(e.target))closeBoost();
    if(!e.target.closest('.boost-bubble'))collapseBoostActions();
  });
  document.addEventListener('keydown',e=>{if(e.key==='Escape'&&boostPopover){e.preventDefault();closeBoost();}});
  addEventListener('resize',e=>{if(e.isTrusted)closeBoost();else positionBoost();});
  addEventListener('scroll',closeBoost,{passive:true});
  new MutationObserver(()=>{if(boostPopover&&!boostPopover.post.isConnected)closeBoost();}).observe(document.querySelector('.doc-container'),{childList:true,subtree:true});
  function jumpButton(box, item, quote=true, topic=config.topic) {
    const row=document.createElement('div'); row.className='topic-reader-result';
    row.append(button('#'+item.floor+' @'+(item.author || ''),()=>topic===config.topic?window.linuxDoPagination?.jump(item.floor):window.intellijBridge?.handleLinkClick('https://linux.do/t/'+topic+'/'+item.floor)));
    text(row,item.text || '');
    if (quote) row.append(button('引用',()=>window.intellijBridge?.quoteReply(item.floor,item.text)));
    box.append(row);
  }
  function search() {
    const box=panel('帖内搜索');
    const input=field(box,'搜索内容'); input.maxLength=500;
    const local=document.createElement('div'), remote=document.createElement('div');
    let page=1, term='', busy=false;
    const find=()=>{
      local.replaceChildren(); const value=input.value.trim().toLocaleLowerCase();
      if (!value) return;
      document.querySelectorAll('.post-entry').forEach(post=>{
        const body=post.querySelector('.post-content').textContent;
        const at=body.toLocaleLowerCase().indexOf(value);
        if(at>=0) jumpButton(local,{floor:Number(post.dataset.postNumber),author:post.dataset.author,text:body.slice(Math.max(0,at-60),at+160)},false);
      });
      if (!local.children.length) text(local,'已加载的内容中没有匹配结果');
    };
    const more=button('下一页',()=>remoteSearch(false)); more.hidden=true;
    async function remoteSearch(reset) {
      if(busy || !input.value.trim()) return;
      busy=true; const version=panelVersion;
      if(reset){page=1; term=input.value.trim(); remote.replaceChildren();}
      more.disabled=true;
      const result=await call('search',0,{query:term,page}); busy=false;
      if(version!==panelVersion) return;
      if(result.error){text(remote,result.error);more.hidden=false;more.disabled=false;more.textContent='重试当前页';return;}
      else { result.items?.forEach(item=>jumpButton(remote,item,false)); if(!result.items?.length) text(remote,'没有匹配结果'); page++; }
      more.hidden=!result.more; more.disabled=false;more.textContent='下一页';
    }
    box.append(button('查找已加载内容',find),button('搜索整个话题',()=>remoteSearch(true)),local,remote,more);
    text(box,'整个话题搜索使用服务器分页，每次只读取一页结果。'); input.focus();
  }
  async function filter(author,popular=false) {
    if(!window.linuxDoPagination?.beginFilter()) { toast('正文正在加载，请稍后重新筛选'); return; }
    const result=await call('filter',0,{author:author || '',popular});
    window.linuxDoPagination.endFilter();
    if(result.error) finish(result);
    else if(!window.linuxDoPagination?.filter(result.ids,result.fragment)) toast('正文正在加载，请稍后重新筛选');
    else { config.filtered=!!author||popular;refreshTools();toast(result.message || '已按服务器结果筛选，保留原始楼层编号'); }
  }
  function directory() {
    const box=panel('当前可用正文目录');
    document.querySelectorAll('.post-entry .post-content h1,.post-entry .post-content h2,.post-entry .post-content h3,.post-entry .post-content h4,.post-entry .post-content h5,.post-entry .post-content h6').forEach(h=>{
      const floor=h.closest('.post-entry').dataset.postNumber;
      box.append(button('#'+floor+' · '+h.textContent,()=>h.scrollIntoView({block:'start',behavior:'smooth'})));
    });
    if(box.children.length===2) text(box,'当前正文没有标题；加载其他楼层后可再次打开目录。');
  }
  function appearance() {
    const box=panel('正文阅读设置');
    const font=field(box,'字号（0 = 沿用 IDE）',config.fontSize || 0,'number'); font.min='0';font.max='32';
    const line=field(box,'行距',config.lineHeight || 1.7,'number'); line.min='1.2';line.max='2.5';line.step='.1';
    const width=field(box,'阅读宽度',config.width || 980,'number'); width.min='480';width.max='1600';
    box.append(button('保存',async()=>{
      const result=await call('appearance',0,{font:Number(font.value),line:Number(line.value),width:Number(width.value)});
      if(!result.error){document.body.style.fontSize=(Number(font.value)||config.defaultFontSize)+'px';document.body.style.lineHeight=line.value;document.querySelector('.doc-container').style.maxWidth=width.value+'px';}
      finish(result);
    }));
  }
  async function bookmarks() {
    finish(await call('openBookmarks',0,{}));
  }
  async function subscription(){
    const box=panel('话题通知');
    text(box,'当前：'+({3:'关注',2:'跟踪',1:'常规',0:'免打扰'}[config.notificationLevel] || '服务器状态尚未提供'));
    [ ['关注',3],['跟踪',2],['常规',1],['免打扰',0] ].forEach(([name,level])=>{
      const b=button(name,async()=>{b.disabled=true;const result=await call('subscription',0,{level});b.disabled=false;finish(result);if(!result.error)text(box,'已设为'+name);});
      b.disabled=config.notificationLevel===null || config.notificationLevel===undefined || !config.loggedIn;box.append(b);
    });
  }
  const tools=document.createElement('details'); tools.className='topic-reader-tools';
  const summary=document.createElement('summary');summary.title='阅读工具';summary.setAttribute('aria-label','阅读工具');
  summary.innerHTML='<svg class="reader-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" aria-hidden="true" focusable="false"><path d="M4 6h16M4 12h16M4 18h16M8 3v6M16 9v6M10 15v6"/></svg>';tools.append(summary);
  const menu=document.createElement('div');menu.className='topic-reader-menu';tools.append(menu);
  const toolItems=[];
  function group(name){const box=document.createElement('section'),heading=document.createElement('strong');heading.textContent=name;box.append(heading);menu.append(box);return box;}
  function tool(box,label,action,available=()=>true){const b=button(label,action);box.append(b);toolItems.push({button:b,available});return b;}
  function refreshTools(){
    toolItems.forEach(item=>item.button.hidden=!item.available());
    menu.querySelectorAll('section').forEach(box=>box.hidden=![...box.querySelectorAll('button')].some(b=>!b.hidden));
  }
  window.refreshDocReaderTools=refreshTools;
  let syncStatus=null;
  const syncBadge=document.createElement('span');syncBadge.className='read-sync-badge';syncBadge.hidden=true;summary.append(syncBadge);
  window.linuxDoSyncStatus=status=>{syncStatus=status;syncBadge.hidden=!status;syncBadge.textContent=status?'待同步':'';summary.title=status||'阅读工具';refreshTools();};
  const navigation=group('阅读'),filters=group('筛选'),account=group('话题');
  const multiple=()=>window.linuxDoPagination?.lastFloor()>1;
  const signedIn=()=>config.loggedIn===true;
  async function edge(last){if(!config.filtered){window.linuxDoPagination?.jump(last?window.linuxDoPagination.lastFloor():1);return;}const result=await call('edge',0,{last});if(result.error)finish(result);else window.linuxDoPagination?.jump(result.floor);}
  tool(navigation,'首楼',()=>edge(false),multiple);
  tool(navigation,'末楼',()=>edge(true),multiple);
  tool(navigation,'未读',()=>window.linuxDoPagination?.jump(config.unreadFloor),()=>signedIn()&&Number(config.unreadFloor)>0&&Number(config.unreadFloor)<=window.linuxDoPagination?.lastFloor());
  tool(navigation,'帖内搜索',search);
  tool(navigation,'目录',directory,()=>!!document.querySelector('.post-entry .post-content :is(h1,h2,h3,h4,h5,h6)'));
  tool(navigation,'阅读设置',appearance);
  tool(filters,'只看楼主',()=>filter(config.author),()=>multiple()&&!!config.author);
  tool(filters,'指定作者',()=>{const box=panel('按作者筛选');const name=field(box,'用户名');box.append(button('查看',()=>filter(name.value.trim())));},multiple);
  tool(filters,'热门回复',()=>filter('',true),multiple);
  tool(filters,'全部楼层',()=>filter(''),()=>config.filtered===true);
  tool(account,'通知',subscription,()=>signedIn()&&config.notificationLevel!==null&&config.notificationLevel!==undefined);
  tool(account,'我的书签',bookmarks,signedIn);
  tool(account,'重试已读同步',async()=>finish(await call('retryReadSync',0)),()=>!!syncStatus&&signedIn());
  if(config.canVote===true || config.userVoted===true) {
    const label=()=> (config.userVoted?'撤回话题投票 ':'话题投票 ')+(config.voteCount ?? 0);
    const vote=button(label(),async()=>{vote.disabled=true;const result=await call('topicVote',0,{});finish(result);vote.disabled=!(config.canVote||config.userVoted)||!config.loggedIn;vote.textContent=label();vote.title='投票余额 '+(config.votesLeft ?? '服务器未提供');});
    vote.title='投票余额 '+(config.votesLeft ?? '服务器未提供');account.append(vote);toolItems.push({button:vote,available:()=>signedIn()&&(config.canVote===true||config.userVoted===true)});
  }
  const stickyWrap = document.getElementById('doc-tools-sticky-wrap');
  if (stickyWrap) stickyWrap.append(tools);
  else {
    const container = document.querySelector('.doc-container');
    if (container) {
      const wrap = document.createElement('div');
      wrap.id = 'doc-tools-sticky-wrap';
      wrap.className = 'doc-tools-sticky-wrap';
      container.prepend(wrap);
      wrap.append(tools);
    } else document.body.append(tools);
  }
  refreshTools();
  new MutationObserver(refreshTools).observe(document.querySelector('.doc-container'),{childList:true,subtree:true});
  document.addEventListener('click',e=>{
    if(!e.target.closest('.topic-reader-tools'))tools.open=false;
    document.querySelectorAll('.post-actions-menu[open]').forEach(el=>{if(!el.contains(e.target)||e.target.closest('button'))el.open=false;});
  });
  document.addEventListener('keydown',e=>{if(e.key==='Escape'){tools.open=false;document.querySelectorAll('.post-actions-menu[open]').forEach(el=>el.open=false);}});
  function positionMenu(el){
    const box=el.querySelector('.post-actions-menu-items,.topic-reader-menu'),r=el.querySelector('summary').getBoundingClientRect();
    box.style.left=Math.max(12,Math.min(innerWidth-box.offsetWidth-12,r.right-box.offsetWidth))+'px';
    box.style.top=Math.max(12,Math.min(innerHeight-box.offsetHeight-12,r.bottom+box.offsetHeight+12<=innerHeight?r.bottom+6:r.top-box.offsetHeight-6))+'px';
  }
  document.addEventListener('toggle',e=>{
    const el=e.target;if(!el.matches('.post-actions-menu,.topic-reader-tools')||!el.open)return;
    document.querySelectorAll('.post-actions-menu[open],.topic-reader-tools[open]').forEach(other=>{if(other!==el)other.open=false;});
    positionMenu(el);
  },true);
  let menuFrame=null;
  function repositionMenus(){
    if(menuFrame!==null)return;
    menuFrame=requestAnimationFrame(()=>{
      menuFrame=null;
      document.querySelectorAll('.post-actions-menu[open],.topic-reader-tools[open]').forEach(el=>{
        const r=el.querySelector('summary').getBoundingClientRect();
        if(r.bottom<0||r.top>innerHeight)el.open=false;
        else positionMenu(el);
      });
    });
  }
  addEventListener('resize',repositionMenus);
  addEventListener('scroll',repositionMenus,{passive:true});
  document.addEventListener('click',async e=>{
    const control=e.target.closest('[data-reader-action]');
    if(control && !control.disabled){
      const post=control.closest('.post-entry');if(!post)return;
      const action=control.dataset.readerAction;
      if(['edit','delete','recover','accept','unaccept','postVote'].includes(action)){await mutate(post,action,control.dataset.direction?{direction:control.dataset.direction}:{});return;}
      const box=panel(control.textContent+' · #'+post.dataset.postNumber),version=panelVersion;
      control.disabled=true;const result=await call(action+'Info',post.dataset.postId,{});control.disabled=false;
      if(version!==panelVersion)return;if(result.error){text(box,result.error);return;}
      if(action==='bookmark'){
        const name=field(box,'收藏名称',result.name || '');name.maxLength=100;
        const reminder=field(box,'提醒时间（本地时间，可空）',result.reminder?new Date(Date.parse(result.reminder)-new Date().getTimezoneOffset()*60000).toISOString().slice(0,16):'','datetime-local');
        box.append(button('保存收藏',()=>mutate(post,'bookmark',{name:name.value,reminder:reminder.value?new Date(reminder.value).toISOString():''})));
        if(result.bookmarked)box.append(button('取消收藏',()=>mutate(post,'unbookmark')));
      }else if(action==='flag'){
        const select=document.createElement('select'); const explanation=text(box,'选择举报原因');
        result.types?.forEach(type=>{const option=document.createElement('option');option.value=String(type.id);option.textContent=type.name;select.append(option);});box.append(select);
        const message=document.createElement('textarea');message.maxLength=4000;message.setAttribute('aria-label','举报说明');box.append(message);
        const submit=button('确认举报',()=>mutate(post,'flag',{type:Number(select.value),message:message.value}));
        const update=()=>{const type=result.types?.find(t=>String(t.id)===select.value);explanation.textContent=type?(type.description||'')+(type.requireMessage?'（必须填写说明）':''):'服务器未提供可用的举报类型';submit.disabled=!type||(type.requireMessage&&!message.value.trim());};select.onchange=message.oninput=update;update();box.append(submit);
      }else if(action==='reaction'){
        text(box,'当前回应：'+(result.current||'无')+'；再次选择当前回应可取消。');
        result.reactions?.forEach(reaction=>box.append(button(reaction,()=>mutate(post,'reaction',{reaction}))));
      }else if(action==='history'){
        const before=document.createElement('pre'),after=document.createElement('pre'),status=text(box,'');text(box,'修改前');box.append(before);text(box,'修改后');box.append(after);
        let current=result,busy=false;
        async function read(revision){if(busy)return;busy=true;earlier.disabled=later.disabled=true;const history=await call('historyInfo',post.dataset.postId,{revision});busy=false;if(version!==panelVersion)return;if(history.error)finish(history);else current=history;show();}
        const earlier=button('较早版本',()=>read(current.previous)),later=button('较新版本',()=>read(current.next));box.append(earlier,later);
        function show(){before.textContent=current.before||'';after.textContent=current.after||'';status.textContent='版本 '+current.version+' · '+(current.reason||'无编辑说明')+(current.unavailable?'；服务器未提供可见差异':'');earlier.disabled=!current.previous;later.disabled=!current.next;}show();
      }else if(action==='replies'){
        let after=1;
        const show=result=>{result.items?.forEach(item=>{jumpButton(box,item);after=Math.max(after,item.floor);});};show(result);
        const more=button('加载更多回复',async()=>{more.disabled=true;const next=await call('repliesInfo',post.dataset.postId,{after});more.disabled=false;if(next.error)finish(next);else{show(next);more.hidden=!next.more;}});more.hidden=!result.more;box.append(more);
      }else if(action==='reactionUsers'){
        let page=0;
        const show=result=>result.items?.forEach(item=>text(box,'@'+item.username+' · '+(item.reaction||'')));show(result);
        const more=button('加载更多回应者',async()=>{more.disabled=true;const next=await call('reactionUsersInfo',post.dataset.postId,{page:++page});more.disabled=false;if(next.error)finish(next);else{show(next);more.hidden=!next.more;}});more.hidden=!result.more;box.append(more);
      }
      return;
    }
    const quote=e.target.closest('aside.quote .quote-controls,[data-context-floor]');
    if(quote){
      const aside=quote.closest('aside.quote'),floor=Number(aside?.dataset.post || quote.dataset.contextFloor),topic=Number(aside?.dataset.topic)||config.topic;
      e.preventDefault();e.stopPropagation();
      const box=panel('引用上下文 · #'+floor), version=panelVersion;
      const result=await call('context',0,{floor,topic});if(version!==panelVersion)return;
      if(result.error)text(box,result.error);else result.items?.forEach(item=>jumpButton(box,item,topic===config.topic,topic));
      box.append(button('定位原帖',()=>window.intellijBridge?.handleLinkClick('https://linux.do/t/'+topic+'/'+floor)));
    }
    const author=e.target.closest('[data-reader-author]');
    if(author&&!author.disabled)showProfile(author.dataset.readerAuthor);
  });
  async function showProfile(username){
    closeBoost();collapseBoostActions();const box=panel('用户信息 · @'+username),version=panelVersion;
    const status=text(box,'正在读取公开资料…');status.setAttribute('role','status');
    const result=await call('profile',0,{username});if(version!==panelVersion)return;
    if(result.error){status.textContent=result.error;box.append(button('重新读取',()=>showProfile(username)));return;}
    status.remove();const header=document.createElement('div');header.className='reader-user-card';
    const initial=document.createElement('span');initial.className='boost-avatar boost-initial';initial.setAttribute('aria-hidden','true');initial.textContent=avatarInitial(result.username ?? username);
    if(!config.hideAvatars && result.avatarUrl){
      const avatar=document.createElement('img');avatar.setAttribute('data-user-avatar','');avatar.alt='';initial.hidden=true;
      header.append(avatar,initial);avatar.src=result.avatarUrl;
    }else header.append(initial);
    const identity=document.createElement('strong');identity.textContent='@'+result.username+(result.name?' · '+result.name:'');header.append(identity);box.append(header);
    const labels={title:'称号',bio_cooked:'简介',created_at:'加入时间',last_seen_at:'最后活跃',trust_level:'信任等级',location:'位置',website:'网站'};
    Object.entries(labels).forEach(([key,label])=>{if(result[key]!==undefined&&result[key]!==null&&result[key]!==''){
      let value=result[key];if(key.endsWith('_at')&&!Number.isNaN(Date.parse(value)))value=new Date(value).toLocaleString();
      text(box,label+'：'+value);
    }});
    if(result.profileUrl)box.append(button('在网页查看完整资料',()=>window.intellijBridge?.handleLinkClick(result.profileUrl)));
  }
  const pollPermissions=new Map();
  function polls(root){
    (root.matches?.('.post-entry')?[root]:root.querySelectorAll('.post-entry')).forEach(post=>{
      const serialized=post.dataset.polls;
      if(!serialized || post.dataset.pollsRendered===serialized+'|'+post.dataset.pollVotes)return;
      post.dataset.pollsRendered=serialized+'|'+post.dataset.pollVotes;
      post.querySelector('.reader-polls')?.remove();
      const data=JSON.parse(serialized);if(!data.length)return;
      const box=document.createElement('div');box.className='reader-polls';
      const votes=JSON.parse(post.dataset.pollVotes || 'null') || {};
      const permission=pollPermissions.get(post.dataset.postId);
      if(!permission && data.some(poll=>poll.status==='open')){
        const prepare=button('参与投票',async()=>{
          prepare.disabled=true;
          const result=await call('pollInfo',post.dataset.postId,{});
          if(result.error){finish(result);prepare.disabled=false;return;}
          pollPermissions.set(post.dataset.postId,{undo:result.undo,groups:result.groups,readOnly:result.readOnly});
          if(pollPermissions.size>400)pollPermissions.delete(pollPermissions.keys().next().value);
          const current=document.querySelector('.post-entry[data-post-id="'+post.dataset.postId+'"]');
          if(current){delete current.dataset.pollsRendered;polls(current);}
        });
        prepare.disabled=!config.loggedIn;prepare.title=config.loggedIn?'读取论坛允许的投票方式':'请先登录';box.append(prepare);
      }
      data.forEach(poll=>{
        const form=document.createElement('form');form.className='reader-poll';form.dataset.pollName=poll.name;

        // Header: title, status badge, total voters count
        const header=document.createElement('div');header.className='reader-poll-header';
        const titleWrap=document.createElement('div');titleWrap.className='reader-poll-title-wrap';
        const titleEl=document.createElement('span');titleEl.className='reader-poll-title';titleEl.textContent=poll.title || poll.name || '问卷调查';titleWrap.append(titleEl);
        const isOpen=poll.status==='open';
        const statusBadge=document.createElement('span');statusBadge.className='reader-poll-badge '+(isOpen?'status-open':'status-closed');statusBadge.textContent=isOpen?'进行中':'已关闭';titleWrap.append(statusBadge);
        header.append(titleWrap);
        const votersCount=Number(poll.voters)||0;
        const metaEl=document.createElement('div');metaEl.className='reader-poll-meta';metaEl.textContent=votersCount+' 人参与';header.append(metaEl);
        form.append(header);

        const groups=String(poll.groups||'').split(',').filter(Boolean);
        const allowed=!!permission && !permission.readOnly && config.loggedIn && isOpen && (!groups.length || groups.some(group=>permission.groups?.includes(group)));
        const reason=!config.loggedIn?'请先登录':!isOpen?'问卷已关闭':!permission?'点击参与投票以读取论坛权限':permission.readOnly?'论坛处于只读状态':!allowed?'不在允许投票的用户组':'';

        // Calculate result totals & denominator
        const hasVotes=poll.options?.some(o=>o.votes!==undefined);
        const totalVotes=poll.options?.reduce((sum,o)=>sum+(Number(o.votes)||0),0)||0;
        const denominator=(poll.type==='multiple'&&votersCount>0)?votersCount:(totalVotes>0?totalVotes:(votersCount>0?votersCount:1));

        const options=[];const rows=document.createElement('div');rows.className='reader-poll-options';form.append(rows);
        poll.options?.forEach(option=>{
          const isUserVote=votes[poll.name]?.includes(option.id)||false;
          const row=document.createElement('div');row.className='reader-poll-option-row'+(isUserVote?' is-user-voted':'');
          const label=document.createElement('label');label.className='reader-poll-option-label';
          const input=document.createElement('input');input.type=poll.type==='multiple'?'checkbox':'radio';input.name=poll.name;input.value=option.id;input.checked=isUserVote;input.disabled=!allowed;

          const body=document.createElement('div');body.className='reader-poll-option-body';
          const optHeader=document.createElement('div');optHeader.className='reader-poll-option-header';
          const optTitleWrap=document.createElement('span');optTitleWrap.className='reader-poll-option-title-wrap';
          const plain=new DOMParser().parseFromString(option.html || String(option.id),'text/html').body.textContent;
          const optTitle=document.createElement('span');optTitle.className='reader-poll-option-title';optTitle.textContent=plain;optTitleWrap.append(optTitle);

          if(isUserVote){
            const votedBadge=document.createElement('span');votedBadge.className='reader-poll-option-voted-badge';votedBadge.textContent='✓ 我的投票';votedBadge.title='您投给了此选项';optTitleWrap.append(votedBadge);
          }
          optHeader.append(optTitleWrap);

          const optVotes=Number(option.votes)||0;
          const percent=hasVotes&&(totalVotes>0||votersCount>0)?Math.min(100,Math.round((optVotes/denominator)*100)):0;
          if(hasVotes){
            const stats=document.createElement('span');stats.className='reader-poll-option-stats';stats.textContent=optVotes+' 票 ';
            const strong=document.createElement('strong');strong.textContent='('+percent+'%)';stats.append(strong);optHeader.append(stats);
          }
          body.append(optHeader);

          if(hasVotes){
            const track=document.createElement('div');track.className='reader-poll-bar-track';track.setAttribute('role','progressbar');track.setAttribute('aria-valuenow',String(percent));track.setAttribute('aria-valuemin','0');track.setAttribute('aria-valuemax','100');
            const fill=document.createElement('div');fill.className='reader-poll-bar-fill'+(isUserVote?' user-voted':'');fill.style.width=percent+'%';track.append(fill);body.append(track);
          }

          if(poll.type==='ranked_choice'){
            row.dataset.option=option.id;const up=button('↑',()=>{if(row.previousElementSibling)rows.insertBefore(row,row.previousElementSibling);}),down=button('↓',()=>{if(row.nextElementSibling)rows.insertBefore(row.nextElementSibling,row);});up.disabled=down.disabled=!allowed;label.append(body,up,down);
          }else label.append(input,body);
          row.append(label);rows.append(row);options.push(input);
        });

        // Actions
        const actions=document.createElement('div');actions.className='reader-poll-actions';
        const submit=button('提交投票',()=>{const chosen=poll.type==='ranked_choice'?Array.from(rows.children).map(row=>row.dataset.option):options.filter(input=>input.checked).map(input=>input.value);mutate(post,'poll',{name:poll.name,options:chosen});});
        submit.className='poll-primary-btn';
        const validate=()=>{const count=options.filter(input=>input.checked).length;const valid=poll.type==='ranked_choice'||(poll.type==='multiple'?count>=Number(poll.min||1)&&count<=Number(poll.max||options.length):count===1);submit.disabled=!allowed||!valid;submit.title=reason||(!valid?'请选择问卷要求的选项数量':'');};options.forEach(input=>input.onchange=validate);validate();actions.append(submit);

        if(votes[poll.name]?.length){const undo=button('撤回投票',()=>mutate(post,'unpoll',{name:poll.name}));undo.disabled=!allowed||!permission?.undo;undo.title=reason||(!permission?.undo?'论坛不允许撤回投票':'');actions.append(undo);}
        form.append(actions);

        // Footer
        const footer=document.createElement('div');footer.className='reader-poll-footer';
        const types={regular:'单选',multiple:'多选',number:'数字',ranked_choice:'排序'},visibility={always:'始终显示',on_vote:'投票后显示',on_close:'关闭后显示',staff_only:'仅工作人员'};
        const typeSpan=document.createElement('span');typeSpan.textContent='类型：'+(types[poll.type]||poll.type)+(poll.type==='multiple'?' (选择 '+(poll.min||1)+' 至 '+(poll.max||options.length)+' 项)':'');footer.append(typeSpan);
        const visSpan=document.createElement('span');visSpan.textContent='结果：'+(visibility[poll.results]||poll.results||'由论坛决定');footer.append(visSpan);
        if(poll.ranked_choice_outcome){const outcomeSpan=document.createElement('span');outcomeSpan.textContent='排序结果：'+JSON.stringify(poll.ranked_choice_outcome);footer.append(outcomeSpan);}
        form.append(footer);
        form.onsubmit=e=>e.preventDefault();

        // Mount: inline in post-content if .poll placeholder exists, otherwise to box
        const inlinePlaceholder=post.querySelector('.post-content .poll[data-poll-name="'+poll.name+'"]')||(data.length===1?post.querySelector('.post-content .poll'):null);
        if(inlinePlaceholder){inlinePlaceholder.innerHTML='';inlinePlaceholder.append(form);}
        else{box.append(form);}
      });
      if(box.hasChildNodes()){post.append(box);}else{box.remove();}
    });
  }
  window.linuxDoPolls=polls;polls(document);checkAvatars(document);
  let pending=false;
  new MutationObserver(()=>{if(pending)return;pending=true;requestAnimationFrame(()=>{pending=false;polls(document);checkAvatars(document);});}).observe(document.querySelector('.doc-container'),{childList:true,subtree:true});
})();
