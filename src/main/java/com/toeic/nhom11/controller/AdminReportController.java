package com.toeic.nhom11.controller;

import com.toeic.nhom11.service.AdminReportService;
import com.toeic.nhom11.service.AdminReportWriter;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.time.LocalDate;
import java.util.NoSuchElementException;

@Controller
@RequestMapping("/admin/reports")
public class AdminReportController {
    private final AdminReportService reports;
    public AdminReportController(AdminReportService reports){this.reports=reports;}
    @GetMapping("/{format:pdf|xlsx}")
    public ResponseEntity<byte[]> all(@PathVariable String format,@RequestParam(defaultValue="0") int days,@RequestParam(defaultValue="") String q,Authentication auth)throws Exception{return download(format,days,q,null,auth);}
    @GetMapping("/student/{id}/{format:pdf|xlsx}")
    public ResponseEntity<byte[]> student(@PathVariable long id,@PathVariable String format,@RequestParam(defaultValue="30") int days,Authentication auth)throws Exception{return download(format,days,"",id,auth);}
    private ResponseEntity<byte[]> download(String format,int days,String q,Long id,Authentication auth)throws Exception{
        if(auth==null||!auth.isAuthenticated()||auth.getAuthorities().stream().noneMatch(a->"ROLE_ADMIN".equals(a.getAuthority())))throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        AdminReportService.Report report;try{report=reports.build(days,q,id);}catch(NoSuchElementException e){throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Không tìm thấy học viên");}
        boolean pdf="pdf".equals(format);byte[] data=pdf?AdminReportWriter.pdf(report):AdminReportWriter.xlsx(report);
        String filename="N11_TOEIC_"+(id==null?"ThongKe":"HocVien_"+id)+"_"+LocalDate.now()+"."+format;
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(pdf?"application/pdf":"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")).header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=\""+filename+"\"").header(HttpHeaders.CACHE_CONTROL,"no-store, private").header("X-Content-Type-Options","nosniff").body(data);
    }
}
