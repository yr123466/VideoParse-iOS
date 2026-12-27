
    if (/验证码|请点下方验证框|人机验证|请先登录|verify you are human|sign in to continue/i.test(document.body.innerText) ||
        document.querySelector('iframe[src*="captcha"],iframe[src*="challenges.cloudflare"]')) return 'blocked';
    const rows = () => Array.from(document.querySelectorAll(
        'video[src],video source[src],a[download],.result a[href],#result a[href],.result img[src],#result img[src],[data-media][href]'
    )).slice(0,80).map(n=>({
        url:n.href||n.src||'', mediaType:n.tagName==='IMG'?'image':(['VIDEO','SOURCE'].includes(n.tagName)?'video':(n.dataset.media||'')),
        quality:(n.dataset.quality||n.innerText||'').trim().slice(0,24),
        cover:n.poster||n.closest('video')?.poster||'',
        title:(document.querySelector('[data-title]')?.dataset.title||'').slice(0,180),
        author:(document.querySelector('[data-author]')?.dataset.author||'').slice(0,60)
    })).filter(r=>r.url.startsWith('https://'));
    if(sent && (document.querySelector('[role="alert"]')?.innerText.match(/解析失败|未找到作品|视频不存在|不含视频/) || document.body.innerText.includes('此链接本站无法解析'))) return "failed";
    if(sent) return [...(window.kxResults?.()||[]),...rows()].filter(r=>!(window.beforeLinks||[]).includes(r.url));
    if(document.querySelector('input[type=password]')) return 'blocked';
    const field=Array.from(document.querySelectorAll('input[type=url],input[type=text],input:not([type]),textarea'))
        .find(n=>!n.disabled && !n.readOnly && n.getClientRects().length && /url|link|链接|地址|粘贴/i.test(n.placeholder+' '+n.name+' '+n.id+' '+n.type));
    if(!field) return 'wait';
    const submit=Array.from((field.form||document).querySelectorAll('button,input[type=submit]'))
        .find(n=>n.getClientRects().length && /^(解析|解析下载|开始解析|下载|提取|parse|download|extract)$/i.test((n.innerText||n.value||'').trim()));
    if(!submit) return 'wait';
    window.beforeLinks=rows().map(r=>r.url);
    Object.getOwnPropertyDescriptor(Object.getPrototypeOf(field),'value').set.call(field,link);
    for(const type of ['input','change']) field.dispatchEvent(new Event(type,{bubbles:true}));
    if(submit.disabled) return 'wait';
    window.kxBegin?.();
    submit.click();
    return 'sent';
    