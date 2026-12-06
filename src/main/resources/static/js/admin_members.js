// 임시 비밀번호는 가입 이메일로만 발송하며 화면·클립보드에 표시하지 않는다.
(function () {
  const V = window.AdminMembersView;
  let currentUser = null;
  let members = [];
  let pending = null;

  function escapeHtml(str) {
    return String(str ?? '').replace(/&/g, '&amp;').replace(/</g, '&lt;')
      .replace(/>/g, '&gt;').replace(/"/g, '&quot;');
  }

  function $(id) { return document.getElementById(id); }

  async function loadMembers() {
    const body = $('memberBody');
    try {
      const res = await fetchAuth('/api/admin/members');
      if (!res.ok) throw new Error();
      members = await res.json();
      $('sectionSubtitle').textContent =
        `총 ${members.length}명. 기존 회원 DB 기준 · 가입일 내림차순.`;
      if (!members.length) {
        body.innerHTML = '<tr><td colspan="4" class="member-empty">아직 가입 회원이 없습니다.</td></tr>';
        return;
      }
      body.innerHTML = members.map((m, i) => `
        <tr>
          <td>${escapeHtml(m.displayName)}<br><span class="login">${escapeHtml(m.loginId)}</span></td>
          <td><span class="member-role">${escapeHtml(m.role)}</span></td>
          <td>${V.fmtDate(m.joinedAt)}</td>
          <td>${V.canIssue(m) ? `<button type="button" class="member-btn" data-issue="${i}">임시 비밀번호 이메일 발송</button>` : ''}${V.canIssue(m) && !m.emailRegistered ? '<small>가입 이메일 등록 필요</small>' : ''}</td>
        </tr>`).join('');
    } catch {
      body.innerHTML = '<tr><td colspan="4" class="member-empty">회원 목록을 불러오지 못했습니다.</td></tr>';
    }
  }

  function openConfirm(member) {
    pending = member;
    $('tpConfirmRows').innerHTML = V.confirmRows(member)
      .map(([k, v]) => `<tr><th>${escapeHtml(k)}</th><td>${escapeHtml(v)}</td></tr>`).join('');
    const same = V.sameNicknameCount(members, member);
    $('tpSameNick').textContent = same > 1 ? `닉네임 「${member.displayName}」 회원이 ${same}명입니다. 아이디를 꼭 확인해 주세요.` : '';
    $('tpSameNick').hidden = same <= 1;
    $('tpConfirmError').hidden = true;
    $('tpIssueBtn').disabled = !member.emailRegistered;
    if (!member.emailRegistered) {
      $('tpConfirmError').textContent = '가입 이메일이 없습니다. 회원이 로그인 후 프로필에 이메일을 등록해야 합니다. 비밀번호를 바꾸지 않았습니다.';
      $('tpConfirmError').hidden = false;
    }
    $('tpConfirm').hidden = false;
  }

  function closeAll() {
    pending = null;
    $('tpConfirm').hidden = true;
    $('tpResult').hidden = true;
  }

  async function issue() {
    if (!pending) return;
    $('tpIssueBtn').disabled = true;
    try {
      const res = await fetchAuth(`/api/admin/members/${encodeURIComponent(pending.userId)}/temporary-password`, { method: 'POST' });
      if (!res.ok) throw new Error((await res.text()) || '발급하지 못했습니다.');
      const r = await res.json();
      $('tpConfirm').hidden = true;
      $('tpResultWho').textContent = `${r.displayName} (${r.loginId})`;
      $('tpResult').hidden = false;
    } catch (e) {
      $('tpConfirmError').textContent = e.message || '발급하지 못했습니다.';
      $('tpConfirmError').hidden = false;
      $('tpIssueBtn').disabled = false;
    }
  }

  function bind() {
    $('memberBody').addEventListener('click', e => {
      const b = e.target.closest('[data-issue]');
      if (b) openConfirm(members[Number(b.dataset.issue)]);
    });
    $('tpIssueBtn').addEventListener('click', issue);
    document.querySelectorAll('[data-tp-close]').forEach(b => b.addEventListener('click', closeAll));
  }

  (async () => {
    currentUser = await ensureCurrentUser();
    if (!currentUser || currentUser.role !== 'ADMIN') { location.href = '/'; return; }
    $('userName').textContent = window.userDisplayName(currentUser);
    bind();
    loadMembers();
  })();
})();
