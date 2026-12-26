// 仅读取页面里已经按角色过滤、聚合过的统计数据。
document.querySelectorAll('[data-chart]').forEach(el => {
  if (!window.echarts) return;
  const data = Array.from(el.children, child => ({
    name:child.dataset.label, value:Number(child.dataset.value)
  }));
  el.replaceChildren();
  const chart = echarts.init(el, null, { renderer:'svg' });
  const theme = {
    color:['#227552','#f4b454','#739fb0','#a3be72','#b5beb9'],
    textStyle:{fontFamily:'Microsoft YaHei, sans-serif',color:'#576c5d'},
    animationDuration:400,
    aria:{enabled:true}
  };
  const money = n => '¥' + Number(n).toFixed(2);
  if (el.dataset.chart === 'trend') {
    chart.setOption({...theme,
      tooltip:{trigger:'axis',valueFormatter:money},
      grid:{left:12,right:22,top:24,bottom:8,containLabel:true},
      xAxis:{type:'category',boundaryGap:false,data:data.map(d=>d.name),
        axisTick:{show:false},axisLine:{show:false},axisLabel:{formatter:s=>s.slice(5).replace('-','/'),margin:16,hideOverlap:true}},
      yAxis:{type:'value',min:0,splitNumber:4,axisLabel:{formatter:'¥{value}'},splitLine:{lineStyle:{type:'dashed',color:'#dfe9de'}}},
      series:[{name:'订单实付',data:data.map(d=>d.value),type:'line',smooth:0.22,
        symbolSize:7,showSymbol:data.length<=7,lineStyle:{width:3},
        areaStyle:{color:new echarts.graphic.LinearGradient(0,0,0,1,[
          {offset:0,color:'rgba(35,144,86,.32)'},{offset:1,color:'rgba(35,144,86,.015)'}])}}]
    });
  } else {
    const total = data.reduce((n,d)=>n+d.value,0);
    chart.setOption({...theme,
      tooltip:{trigger:'item',formatter:'{b}　{c} 笔（{d}%）'},
      legend:{bottom:1,icon:'circle',itemWidth:9,itemHeight:9},
      title:{text:total+' 笔',left:'center',top:'32%',textStyle:{fontSize:21,color:'#18422e'}},
      series:[{type:'pie',center:['50%','39%'],radius:['46%','66%'],
        data:data.filter(d=>d.value>0),label:{show:false},itemStyle:{borderColor:'#fff',borderWidth:3,borderRadius:4}}]
    });
  }
  new ResizeObserver(()=>chart.resize()).observe(el);
});
