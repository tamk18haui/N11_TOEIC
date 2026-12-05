<%@ page pageEncoding="UTF-8" %>
<%@ include file="../fragments/head.jspf" %>
<%@ include file="../fragments/header.jspf" %>
<section class="page-hero"><div class="container container-n11"><div class="section-caption">TÀI KHOẢN CÁ NHÂN</div><h1>Hồ sơ cá nhân</h1><p>Quản lý thông tin và bảo mật tài khoản của bạn.</p></div></section>
<section class="page-section"><div class="container container-n11">
<c:if test="${not empty successMessage}"><div class="alert alert-success" role="status"><c:out value="${successMessage}"/></div></c:if>
<c:if test="${not empty errorMessage}"><div class="alert alert-danger" role="alert"><c:out value="${errorMessage}"/></div></c:if>
<div class="row g-4"><div class="col-lg-4"><div class="panel-card text-center"><div class="auth-icon mx-auto"><svg class="icon icon-lg"><use href="${pageContext.request.contextPath}/assets/img/icons.svg#user"></use></svg></div>
<h3 class="mt-3"><c:out value="${profile.full_name}"/></h3><p class="text-break"><c:out value="${profile.email}"/></p><span class="pill pill-primary">${profile.role eq 'ADMIN' ? 'Quản trị viên' : 'Học viên'}</span><div class="mt-4"><a class="btn btn-soft" href="${pageContext.request.contextPath}/history">Lịch sử học tập</a></div></div></div>
<div class="col-lg-8"><div class="panel-card mb-4"><h2 class="account-section-title">Cập nhật hồ sơ</h2>
<form method="post" action="${pageContext.request.contextPath}/profile"><input type="hidden" name="${_csrf.parameterName}" value="${_csrf.token}"/>
<label for="fullName" class="form-label mt-3">Họ và tên</label><input id="fullName" name="fullName" class="form-control" required minlength="2" maxlength="120" value="<c:out value='${profile.full_name}'/>"/>
<label for="profileEmail" class="form-label mt-3">Email đăng nhập</label><input id="profileEmail" class="form-control" type="email" readonly value="<c:out value='${profile.email}'/>"/>
<label for="phone" class="form-label mt-3">Số điện thoại</label><input id="phone" name="phone" class="form-control" type="tel" maxlength="20" value="<c:out value='${profile.phone}'/>"/>
<label for="target" class="form-label mt-3">Điểm TOEIC mục tiêu</label><input id="target" name="target" class="form-control" type="number" min="10" max="990" step="5" value="<c:out value='${profile.target_toeic_score}'/>"/>
<button type="submit" class="btn btn-primary mt-4">Lưu thay đổi</button></form></div>
<div class="panel-card"><h2 class="account-section-title">Đổi mật khẩu</h2><form method="post" action="${pageContext.request.contextPath}/profile/password"><input type="hidden" name="${_csrf.parameterName}" value="${_csrf.token}"/>
<label for="currentPassword" class="form-label mt-3">Mật khẩu hiện tại</label><input type="password" id="currentPassword" name="currentPassword" class="form-control" autocomplete="current-password" required maxlength="72"/>
<label for="newPassword" class="form-label mt-3">Mật khẩu mới</label><input type="password" id="newPassword" name="newPassword" class="form-control" autocomplete="new-password" required minlength="8" maxlength="64"/>
<label for="confirmPassword" class="form-label mt-3">Xác nhận mật khẩu mới</label><input type="password" id="confirmPassword" name="confirmPassword" class="form-control" autocomplete="new-password" required minlength="8" maxlength="64"/>
<small class="d-block mt-2 text-muted">Mật khẩu cần chữ hoa, chữ thường, ký tự đặc biệt. Sau khi đổi, bạn sẽ đăng nhập lại.</small><button class="btn btn-primary mt-4" type="submit">Đổi mật khẩu</button></form></div></div></div></div></section>
<%@ include file="../fragments/footer.jspf" %>
<%@ include file="../fragments/scripts.jspf" %>
