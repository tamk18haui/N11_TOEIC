package com.toeic.nhom11.service;

import com.toeic.nhom11.dao.ProfileDao;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProfileService {
    private final ProfileDao dao;
    private final PasswordEncoder encoder;
    public ProfileService(ProfileDao dao,PasswordEncoder encoder){this.dao=dao;this.encoder=encoder;}
    public Map<String,Object> profile(String email){return dao.profile(email);}
    public List<Map<String,Object>> history(String email){return dao.history(((Number)dao.profile(email).get("id")).longValue());}
    @Transactional public void update(String email,String name,String phone,Integer target){
        name=name==null?"":name.strip().replaceAll("\\s+"," ");
        phone=phone==null?"":phone.strip();
        if(name.length()<2||name.length()>120||!name.matches("^[\\p{L}][\\p{L} .'-]*$"))throw new IllegalArgumentException("Họ tên cần 2–120 ký tự hợp lệ.");
        if(!phone.matches("^[0-9+() .-]{0,20}$"))throw new IllegalArgumentException("Số điện thoại không hợp lệ.");
        if(target!=null&&(target<10||target>990||target%5!=0))throw new IllegalArgumentException("Mục tiêu từ 10 đến 990, bội số 5.");
        long id=((Number)dao.lockedUser(email).get("id")).longValue();
        dao.updateProfile(id,name,phone.isEmpty()?null:phone,target);
    }
    @Transactional public void password(String email,String current,String next,String confirm){
        if(current==null||current.isEmpty()||current.getBytes(StandardCharsets.UTF_8).length>72)throw new IllegalArgumentException("Mật khẩu hiện tại không đúng.");
        if(next==null||next.length()<8||next.length()>64||next.getBytes(StandardCharsets.UTF_8).length>72||!next.matches("^(?=.*[a-z])(?=.*[A-Z])(?=.*[\\p{P}\\p{S}])\\S{8,64}$"))throw new IllegalArgumentException("Mật khẩu mới cần 8–64 ký tự, chữ hoa, chữ thường và ký tự đặc biệt; tối đa 72 byte.");
        if(!next.equals(confirm))throw new IllegalArgumentException("Xác nhận mật khẩu không khớp.");
        if(next.equals(current))throw new IllegalArgumentException("Mật khẩu mới phải khác mật khẩu hiện tại.");
        var user=dao.lockedUser(email);
        if(!encoder.matches(current,user.get("password_hash").toString()))throw new IllegalArgumentException("Mật khẩu hiện tại không đúng.");
        dao.changePassword(((Number)user.get("id")).longValue(),encoder.encode(next));
    }
}
