
    (()=>{
      let active=false;
      const out=[];
      window.kxBegin=()=>{active=true;out.length=0};
      window.kxResults=()=>out.slice(0,80);
      const same=u=>{try{return new URL(u).origin===location.origin}catch{return false}};
      const clean=(s,max=180)=>typeof s==='string'?s.slice(0,max):'';
      const media=s=>typeof s==='string' && s.length<8192 && /^https:\/\/[^?#]+\.(mp4|mov|m4v|jpg|jpeg|webp|png|heic)(\?|#|$)/i.test(s);
      function read(body) {
        const d=body?.data?.result??body?.data??body?.result??body;
        if(!d || typeof d!=='object')return;
        const meta={title:clean(d.title||d.desc),author:clean(d.author?.name||d.author?.nickname||d.author,60),
          cover:media(d.cover)?d.cover:''};
        let budget=160;
        function visit(v,depth=0,hint='') {
          if(--budget<0||depth>4||out.length>=80||!v)return;
          if(Array.isArray(v)){for(const x of v.slice(0,80))visit(x,depth+1,hint);return}
          const url=typeof v==='string'?v:v.downloadUrl||v.videoUrl||v.download_url||v.video_url||v.play_url||v.url||v.src;
          const type=(v.video_url||v.videoUrl||v.play_url)?'video':hint;
          const typed=type && typeof url==='string' && url.startsWith('https://') && url.length<8192;
          if((media(url)||typed)&&!out.some(x=>x.url===url))out.push({...meta,url,mediaType:type,quality:clean(v.quality||v.label,24)});
          if(typeof v==='object')for(const key of ['video','videos','images','photos','formats','video_backup','downloads','medias','streams'])
            if(v[key])visit(v[key],depth+1,['images','photos'].includes(key)?'image':key.startsWith('video')?'video':'');
        }
        visit(d);
      }
      const original=Response.prototype.json;
      Response.prototype.json=async function(...args) {
        const value=await original.apply(this,args);
        try{if(active&&this.ok&&same(this.url)&&this.headers.get('content-type')?.includes('json'))read(value)}catch{}
        return value;
      };
      const send=XMLHttpRequest.prototype.send;
      XMLHttpRequest.prototype.send=function(...args) {
        if(active)this.addEventListener('load',()=>{
          try{
            if(this.status!==200||!same(this.responseURL)||!this.getResponseHeader('content-type')?.includes('json'))return;
            if(this.responseType==='json')read(this.response);
            else if((!this.responseType||this.responseType==='text')&&this.responseText.length<1048576)read(JSON.parse(this.responseText));
          }catch{}
        },{once:true});
        return send.apply(this,args);
      };
    })();
    