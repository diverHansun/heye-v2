// 仅填入本机登录页提供的演示账号，不代替用户提交表单。
const demoOptions = document.querySelector('.demo-options');
if (demoOptions) {
  const form = document.getElementById('account-form');
  const hint = demoOptions.querySelector('[data-demo-hint]');
  const choices = demoOptions.querySelectorAll('.demo-account');
  const resetChoice = () => {
    choices.forEach(button => button.setAttribute('aria-pressed', 'false'));
    hint.textContent = '选择角色，自动填写';
  };
  choices.forEach(button => button.addEventListener('click', () => {
    resetChoice();
    form.elements.namedItem('username').value = button.dataset.username;
    form.elements.namedItem('password').value = button.dataset.password;
    button.setAttribute('aria-pressed', 'true');
    hint.textContent = '已填入 · ' + button.dataset.title;
    demoOptions.querySelector('.demo-farms')?.removeAttribute('open');
    form.querySelector('button').focus({preventScroll:true});
  }));
  form.addEventListener('input', resetChoice);
}

// 商城轮播和数量控件
const slides = [...document.querySelectorAll('[data-slide]')];
const dots = [...document.querySelectorAll('.pages button')];
let current = 0;
function show(index) {
  current = (index + slides.length) % slides.length;
  slides.forEach((slide,i) => {
    slide.hidden = i !== current;
    dots[i].classList.toggle('on', i === current);
    dots[i].setAttribute('aria-pressed', String(i === current));
  });
}
dots.forEach((dot,i) => dot.addEventListener('click', () => show(i)));
document.querySelectorAll('.arrows button').forEach((el,i) => {
  el.addEventListener('click', () => show(current + (i ? 1 : -1)));
});
document.querySelectorAll('[data-step]').forEach(button => {
  button.addEventListener('click', () => {
    const field = button.parentElement.querySelector('input');
    button.dataset.step === '1' ? field.stepUp() : field.stepDown();
  });
});
document.addEventListener('click', e => {
  const profile = document.querySelector('.profile[open]');
  if (profile && !profile.contains(e.target)) profile.open = false;
});

// 保留正在填写的表单，后台只刷新角标。新通知可从提示直接进入消息中心。
const bell = document.querySelector('.inbox-bell');
if (bell) {
  const badge = bell.querySelector('b');
  const nudge = document.querySelector('.nudge');
  let latest = Number(bell.dataset.latest);
  let busy = false;
  let timer;
  nudge.querySelector('button').addEventListener('click',()=>nudge.hidden=true);
  const refresh = async () => {
    if (document.hidden || busy) return;
    busy = true;
    try {
      const response = await fetch('/notifications/unread',{cache:'no-store',headers:{Accept:'application/json'}});
      if (!response.ok || !response.headers.get('content-type')?.includes('application/json')) return;
      const data = await response.json();
      badge.textContent = String(data.count);
      badge.hidden = data.count===0;
      if (data.latest > latest) {
        nudge.querySelector('a').textContent = data.title + '　查看消息 →';
        nudge.hidden = false;
        clearTimeout(timer);
        timer = setTimeout(()=>nudge.hidden=true,9000);
        latest = data.latest;
      }
      bell.title = '消息中心 · ' + data.count + ' 条未读';
    } catch {
      bell.title = '消息暂未刷新，稍后自动重试';
    } finally { busy = false; }
  };
  setInterval(refresh,15000);
  document.addEventListener('visibilitychange',refresh);
}
const selectedTab = document.querySelector('.desk-nav .chosen');
if (selectedTab) selectedTab.parentElement.scrollLeft = selectedTab.offsetLeft - selectedTab.parentElement.offsetLeft - 12;

// 按品种推荐环节，不自动生成日期或生产记录。
const traceFlows = document.getElementById('trace-flows');
if (traceFlows) {
  const fields = traceFlows.closest('form').elements;
  const productName = fields.namedItem('name');
  const category = fields.namedItem('category');
  const first = fields.namedItem('firstStage');
  const choices = [...traceFlows.content.querySelectorAll('optgroup')];
  let currentFlow, selected;
  first.addEventListener('change', () => { selected = first.value; });
  const updateFlow = () => {
    const flow = choices.find(({dataset}) => dataset.category === category.value &&
      (!dataset.keywords || dataset.keywords.split('|').some(word => productName.value.includes(word))));
    if (flow === currentFlow) return;
    first.querySelector('[data-category]')?.remove();
    if (flow) first.prepend(flow.cloneNode(true));
    currentFlow = flow;
    if (selected && [...first.options].some(option => option.value === selected)) first.value = selected;
    else {
      selected = undefined;
      first.selectedIndex = 0;
    }
  };
  productName.addEventListener('input', updateFlow);
  category.addEventListener('change', updateFlow);
  updateFlow();
}
