package com.flashcart.address.service;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;
import static org.springframework.http.HttpStatus.*;
import com.flashcart.address.dto.AddressRequest;

@Service
@RequiredArgsConstructor
@Transactional
public class AddressService {
    private final JdbcTemplate db;

    public long create(long uid, AddressRequest a) {
        return db.queryForObject("""
            INSERT INTO addresses(user_id,full_name,phone,address_line,city,state,pincode)
            VALUES (?,?,?,?,?,?,?) RETURNING id
            """, Long.class, uid,a.fullName(),a.phone(),a.addressLine(),a.city(),a.state(),a.pincode());
    }

    public Object list(long uid) {
        return db.queryForList("SELECT * FROM addresses WHERE user_id=? ORDER BY id DESC",uid);
    }

    public void edit(long uid, long id, AddressRequest a) {
        int count = db.update("""
            UPDATE addresses SET full_name=?,phone=?,address_line=?,city=?,state=?,pincode=?
            WHERE user_id=? AND id=?
            """,a.fullName(),a.phone(),a.addressLine(),a.city(),a.state(),a.pincode(),uid,id);
        if (count != 1) throw new ResponseStatusException(NOT_FOUND);
    }

    public void remove(long uid, long id) {
        if (db.update("DELETE FROM addresses WHERE user_id=? AND id=?",uid,id) != 1)
            throw new ResponseStatusException(NOT_FOUND);
    }
}
