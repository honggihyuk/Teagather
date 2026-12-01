/* Teagather — gathering.js (모임 화면)
   - 소개 더보기 : [data-clamp] + [data-clamp-toggle] (넘칠 때만 버튼을 보인다)
   - 좋아요 : form[data-like] 를 fetch 로 보내고 숫자만 바꾼다 (JS 가 꺼져 있으면 폼 제출로 동작)
   - 글쓰기 : 글자 수, 사진 미리보기, 장수·크기 확인 (서버에서도 다시 확인한다) */
(function () {
    'use strict';

    // ---------- 소개 더보기 ----------
    document.querySelectorAll('[data-clamp]').forEach(function (p) {
        var btn = p.parentElement.querySelector('[data-clamp-toggle]');
        if (!btn) return;
        if (p.scrollHeight > p.clientHeight + 2) btn.hidden = false;
        btn.addEventListener('click', function () {
            var open = p.classList.toggle('open');
            btn.textContent = open ? '접기' : '더보기';
        });
    });

    // ---------- 좋아요 ----------
    document.querySelectorAll('form[data-like]').forEach(function (form) {
        form.addEventListener('submit', function (e) {
            e.preventDefault();
            var btn = form.querySelector('button');
            var on = form.querySelector('input[name=on]');
            if (btn.disabled) return;
            btn.disabled = true;
            fetch(form.action, { method: 'POST', body: new FormData(form), headers: { 'Accept': 'application/json' }, credentials: 'same-origin' })
                .then(function (res) { return res.json().then(function (body) { return { ok: res.ok, body: body }; }); })
                .then(function (r) {
                    if (!r.ok) throw new Error(r.body && r.body.message || '좋아요를 처리하지 못했어요.');
                    var liked = !!r.body.liked;
                    btn.classList.toggle('on', liked);
                    btn.setAttribute('aria-pressed', String(liked));
                    form.querySelector('[data-like-count]').textContent = r.body.count;
                    on.value = String(!liked);
                })
                .catch(function () { form.submit(); })      // 실패하면 일반 제출로 (서버가 안내를 보여 준다)
                .finally(function () { btn.disabled = false; });
        });
    });

    // ---------- 글쓰기 ----------
    var form = document.querySelector('form[data-post-form]');
    if (!form) return;

    var text = form.querySelector('[data-count]');
    var counter = form.querySelector('[data-counter]');
    function count() { counter.textContent = text.value.length.toLocaleString('ko-KR') + ' / 4,000'; }
    text.addEventListener('input', count);
    count();

    var max = parseInt(form.dataset.max, 10) || 10;
    var input = form.querySelector('[data-files]');
    var previews = form.querySelector('[data-new-previews]');
    var error = form.querySelector('[data-file-error]');
    var MAX_BYTES = 10 * 1024 * 1024;

    function keptExisting() {
        var existing = parseInt(form.dataset.existing, 10) || 0;
        return existing - form.querySelectorAll('[data-remove]:checked').length;
    }
    function check() {
        var files = Array.prototype.slice.call(input.files || []);
        var msg = '';
        if (keptExisting() + files.length > max) msg = '사진은 ' + max + '장까지 올릴 수 있어요.';
        else if (files.some(function (f) { return f.size > MAX_BYTES; })) msg = '사진 한 장은 10MB 까지 올릴 수 있어요.';
        else if (files.some(function (f) { return !/^image\/(jpeg|png|gif|webp)$/.test(f.type); })) msg = '사진(jpg, png, gif, webp)만 올릴 수 있어요.';
        error.textContent = msg;
        error.hidden = !msg;
        return !msg;
    }
    input.addEventListener('change', function () {
        previews.innerHTML = '';
        Array.prototype.forEach.call(input.files || [], function (f) {
            if (!/^image\//.test(f.type)) return;
            var box = document.createElement('div');
            box.className = 'p';
            var img = document.createElement('img');
            img.alt = '';
            img.src = URL.createObjectURL(f);
            img.onload = function () { URL.revokeObjectURL(img.src); };
            box.appendChild(img);
            previews.appendChild(box);
        });
        check();
    });
    form.addEventListener('change', function (e) { if (e.target.matches('[data-remove]')) check(); });
    form.addEventListener('submit', function (e) {
        if (!check()) {
            e.preventDefault();
            e.stopImmediatePropagation();
            delete form.dataset.sent;
            input.focus();
        }
    }, true);
})();
