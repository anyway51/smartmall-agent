package com.smartmall.user.mapper;

import com.smartmall.user.model.UserAccount;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Optional;

@Mapper
public interface UserMapper {

    int insert(UserAccount user);

    Optional<UserAccount> findByUsername(@Param("username") String username);

    Optional<UserAccount> findById(@Param("id") long id);
}
