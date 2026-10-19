package org.backend.address.service;

import org.backend.address.dto.request.AddressRequest;
import org.backend.address.entity.Address;

public interface AddressService {

    /**
     * Kiểm tra tỉnh / phường rồi ghi vào {@code existing} (null thì tạo mới). Bỏ qua {@code request.id}: chủ sở hữu
     * truyền địa chỉ đang gắn với mình, không cho trỏ sang địa chỉ của bản ghi khác.
     */
    Address save(AddressRequest request, Address existing);

    /** Lưu một dòng mới cùng nội dung với {@code source} để hai bản ghi không dùng chung địa chỉ; null nếu source null. */
    Address copy(Address source);

    /** "Số 1 Láng Hạ, Phường Láng Hạ, Thành phố Hà Nội"; null nếu không có địa chỉ. */
    String format(Address address);
}
