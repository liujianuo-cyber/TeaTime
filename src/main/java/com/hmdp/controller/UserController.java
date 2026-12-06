package com.hmdp.controller;
import com.hmdp.dto.*;import com.hmdp.service.IUserService;import org.springframework.web.bind.annotation.*;import javax.annotation.Resource;import javax.servlet.http.HttpSession;
@RestController @RequestMapping("/user")
public class UserController {
 @Resource private IUserService userService;
 @PostMapping("/code") public Result sendCode(@RequestParam String phone,HttpSession session){return userService.sendCode(phone,session);}
 @PostMapping("/login") public Result login(@RequestBody LoginFormDTO form,HttpSession session){return userService.login(form,session);}
 @PostMapping("/logout") public Result logout(@RequestHeader(value="authorization",required=false) String token){return userService.logout(token);}
 @GetMapping("/me") public Result me(){return userService.me();}
}
