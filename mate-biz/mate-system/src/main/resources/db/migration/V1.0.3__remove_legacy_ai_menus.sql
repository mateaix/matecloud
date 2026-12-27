-- Soft-delete legacy mate-ai menu entries (replaced by mate-agent unified studio & /agent/models).
UPDATE mate_menu
SET deleted = 1
WHERE id IN (
    '300', '301', '3011', '3012',
    '302', '3021', '3022', '3023',
    '303', '3031', '3032',
    '304', '3041', '3042', '3043',
    '305', '3051', '3052', '3053', '3054',
    '306', '3061',
    '320', '321'
);
