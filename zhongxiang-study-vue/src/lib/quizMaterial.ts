import type { QuizQuestion } from '@/api/quiz'
import { renderCircledItems } from '@/modules/quiz/utils/renderCircledItems'

function escapeHtml(value: string): string {
  return String(value).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[c]!)
}

  function materialTable(headers: string[], rows: string[][], caption: string){
    let h = '<div class="question-material"><div class="material-scroll" tabindex="0" role="region" aria-label="题目数据表，可左右滚动"><table class="material-table"><caption>' + escapeHtml(caption || '题目数据') + '</caption><thead><tr>';
    headers.forEach(function(v){ h += '<th scope="col">' + escapeHtml(v) + '</th>'; });
    h += '</tr></thead><tbody>';
    rows.forEach(function(row){
      h += '<tr>';
      row.forEach(function(v,i){ h += (i ? '<td>' : '<th scope="row">') + escapeHtml(v) + (i ? '</td>' : '</th>'); });
      h += '</tr>';
    });
    return h + '</tbody></table></div></div>';
  }
  export function renderQuizStem(q: Pick<QuizQuestion, 'code' | 'stem'>){
    if(q.code==='GX167'){
      return '<p class="stem-copy">'+escapeHtml(q.stem.split('\n')[0])+'</p><div class="question-material org-chart"><div class="org-root">总经理</div><div class="org-depts">'+['硬件部经理|员工','软件部经理|员工','质量部经理|员工','项目部经理|项目经理'].map(function(v){let t=v.split('|');return '<div class="org-branch"><div>'+t[0]+'</div><div>'+t[1]+'</div></div>';}).join('')+'</div><div class="org-channel">项目协调 · 横向贯通</div></div>';
    }
    if(q.code==='GX408'){
      return '<p class="stem-copy">'+escapeHtml(q.stem.split('\n')[0])+'</p>'+materialTable(['方案','投入（万元）','强需求 70% · 价值','弱需求 30% · 价值'],[['建设新厂房','100','200 万元','90 万元'],['升级现有厂房','60','120 万元','60 万元']],'决策分支 · 根据原卷图重排');
    }

    let lines = q.stem.split('\n'), out = '';
    for(let i=0;i<lines.length;i++){
      let line = lines[i], match = line.match(/^（原卷表[：:]\s*(.+)）$/);
      if(match){
        let rows: string[][]=[], j=i+1;
        while(j<lines.length && /^[^：]+：/.test(lines[j]) && !/^注：|^项目总预算|^报告日期/.test(lines[j])){
          let cut=lines[j].indexOf('：');
          rows.push([lines[j].slice(0,cut)].concat(lines[j].slice(cut+1).split(/\s*\/\s*/).map(function(v){return v.trim();}))); j++;
        }
        // 补录表头的分隔斜杠可能只在一侧有空格，单位里的斜杠仍保留。
        let headers = match[1].split(/\s+\/\s*|\s*\/\s+/);
        if(q.code==='GX065'){
          headers=['原材料','金属A（克/吨）','金属B（克/吨）','单价（万元/吨）'];
          rows=rows.map(function(r){return [r[0]].concat(r[1].split('，').map(function(v){return v.replace(/^(金属A|金属B|单价)\s*/, '');}));});
        }
        if(rows.length && rows.every(function(r){return r.length===headers.length+1;})) headers.unshift('项目');
        if(rows.length && rows.every(function(r){return r.length===headers.length;})){
          out+=materialTable(headers,rows,'原卷数据'); i=j-1; continue;
        }
      }
      if(q.code==='GX502' && line.indexOf('（原卷表')===0){
        let rows: string[][]=[];
        while(i+1<lines.length && /^员工\d+：/.test(lines[i+1])){
          let pair=lines[++i].split('：'); rows.push([pair[0]].concat('ABCDEF'.split('').map(function(c){return pair[1].indexOf(c)>=0?'参加':'·';})));
        }
        out+=materialTable(['员工','课程 A','课程 B','课程 C','课程 D','课程 E','课程 F'],rows,'考试安排');continue;
      }
      if(q.code==='GX136' && line.indexOf('（原卷表')===0){
        let rows: string[][]=[];
        for(let a=1;a<=8;a++){
          let values=a<8?lines[++i].split('：')[1].split('、'):[];
          rows.push([a+' 号井'].concat(Array.from({length:8},function(_,b){return b<a?'·':values[b-a];})));
        }
        out+=materialTable(['距离（海里）','1','2','3','4','5','6','7','8'],rows,'油井距离 · 上三角数据');continue;
      }
      if(/^注：/.test(line)) out+='<p class="material-note">'+escapeHtml(line)+'</p>';
      else if(line.indexOf('（原卷图')===0) out+='<div class="question-material material-description">'+escapeHtml(line)+'</div>';
      else out+=renderCircledItems(line, escapeHtml) ?? '<p class="stem-copy">'+escapeHtml(line)+'</p>';
    }
    return out;
  }
