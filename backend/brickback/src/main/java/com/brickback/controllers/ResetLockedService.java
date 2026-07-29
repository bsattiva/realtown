package com.brickback.controllers;

import com.brickback.entity.ResetLocked;
import com.brickback.repository.ResetLockedRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class ResetLockedService {
    private final ResetLockedRepository resetLockedRepository;
    @Autowired
    public ResetLockedService(ResetLockedRepository resetLockedRepository) {
        this.resetLockedRepository = resetLockedRepository;
    }

    public boolean isIpLocked(String ip) {
        return resetLockedRepository.findByAddress(ip)
                .map(com.brickback.entity.ResetLocked::isLocked)
                .orElse(false);
    }

    public void lockIp(String ip) {
        resetLockedRepository.findByAddress(ip).ifPresentOrElse(
                locked -> {
                    locked.setLocked(true);
                    resetLockedRepository.save(locked);
                },
                () -> {
                    var locked = new ResetLocked();
                    locked.setAddress(ip);
                    locked.setLocked(true);
                    resetLockedRepository.save(locked);
                }
        );
    }

    public boolean isLockedByIp(String ip) {
        return resetLockedRepository.findLockedByAddress(ip).orElse(false);
    }


}
