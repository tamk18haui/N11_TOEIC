<%@ page pageEncoding="UTF-8" %>
<%@ include file="../fragments/head.jspf" %>
<%@ include file="../fragments/header.jspf" %>
<section class="page-hero"><div class="container container-n11"><div class="section-caption">HỌC TẬP</div><h1>Lịch sử học tập</h1><p>100 lượt học và thi đã hoàn thành gần nhất.</p></div></section>
<section class="page-section"><div class="container container-n11"><div class="panel-card"><div class="table-responsive"><table class="table align-middle"><thead><tr><th>Kỹ năng</th><th>Bài học / đề thi</th><th>Thời gian</th><th>Số câu đúng</th><th>Điểm quy đổi</th><th></th></tr></thead><tbody>
<c:forEach items="${activities}" var="a"><tr><td><c:out value="${a.skill}"/></td><td><c:out value="${a.title}"/></td><td><c:out value="${a.submitted_at}"/></td><td>${a.correct_count}/${a.total_count}</td><td><c:out value="${a.scaled_score}" default="—"/></td><td><a class="btn btn-soft btn-sm" href="${pageContext.request.contextPath}<c:out value='${a.link}'/>">Xem</a></td></tr></c:forEach>
<c:if test="${empty activities}"><tr><td colspan="6" class="text-center py-4">Chưa có lượt học hoàn thành.</td></tr></c:if></tbody></table></div><a class="btn btn-soft" href="${pageContext.request.contextPath}/exams/history">Lịch sử thi thử</a></div></div></section>
<%@ include file="../fragments/footer.jspf" %>
<%@ include file="../fragments/scripts.jspf" %>
